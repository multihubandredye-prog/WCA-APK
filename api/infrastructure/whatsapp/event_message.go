package whatsapp

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"path/filepath"
	"regexp"
	"strings"
	"time"

	"encoding/base64"
	"encoding/json"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/types"

	"github.com/multihubandredye-prog/WCA-APK/api/config"
	domainSend "github.com/multihubandredye-prog/WCA-APK/api/domains/send"
	"github.com/multihubandredye-prog/WCA-APK/api/infrastructure/pollstore"
	pkgError "github.com/multihubandredye-prog/WCA-APK/api/pkg/error"
	"github.com/multihubandredye-prog/WCA-APK/api/pkg/utils"
	"github.com/sirupsen/logrus"
	"go.mau.fi/whatsmeow/types/events"
	"google.golang.org/protobuf/reflect/protoreflect"
)

var reMention = regexp.MustCompile(`\B@\w+`)

// errEventoDescartado marca a mensagem que nao tem tipo reconhecido: ela nao
// vira webhook (antes chegava ao aplicativo como "Type": "Unknown").
var errEventoDescartado = errors.New("mensagem sem tipo reconhecido")

// unknownMessageType e' o retorno de getMessagePascalType quando nenhum campo
// conhecido do protobuf esta preenchido. Nunca sai da API: vira descarte.
const unknownMessageType = "Unknown"

// Event types for webhook payload
const (
	EventTypeMessage         = "message"
	EventTypeMessageReaction = "message.reaction"
	EventTypeMessageRevoked  = "message.revoked"
	EventTypeMessageEdited   = "message.edited"
	EventTypeMessagePollVote = "message.poll_vote"
	EventTypeStatusResponseMessage = "status.response"
	// Tipo próprio da mensagem apagada. Antes o aviso saía com
	// "Type": "Unknown" (nenhum campo de conteúdo no corpo do protocolo), e o
	// aplicativo tratava "Unknown" como aviso sem tipo. Agora o próprio tipo
	// identifica o apagado, e "Unknown" deixa de existir no webhook.
	MessageTypeRevoked = "RevokedMessage"
)

// WebhookEvent is the top-level structure for webhook payloads
type WebhookEvent struct {
	Event    string         `json:"Event"`
	DeviceID string         `json:"DeviceID"`
	Payload  map[string]any `json:"Payload"`
}

type webhookContactPayload struct {
	DisplayName string `json:"DisplayName"`
	VCard       string `json:"VCard"`
	PhoneNumber string `json:"PhoneNumber,omitempty"`
}

// TriggerWebhookForSentMessage manually triggers a webhook event for a message that was just sent.
// This is useful for ensuring immediate outgoing notifications for API calls without waiting for server echos.
func TriggerWebhookForSentMessage(ctx context.Context, client *whatsmeow.Client, recipient types.JID, msg *waE2E.Message, ts whatsmeow.SendResponse) {
	evt := &events.Message{
		Info: types.MessageInfo{
			ID:        ts.ID,
			Timestamp: ts.Timestamp,
			MessageSource: types.MessageSource{
				IsFromMe: true,
				Sender:   *client.Store.ID,
				Chat:     recipient,
			},
		},
		Message: msg,
	}

	// We wrap in a goroutine to not block the main API response
	go func() {
		webhookCtx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
		defer cancel()
		if err := forwardMessageToWebhook(webhookCtx, client, evt); err != nil {
			logrus.Warnf("Failed to trigger manual outgoing webhook for %s: %v", ts.ID, err)
		}
	}()
}

// forwardMessageToWebhook is a helper function to forward message event to webhook url
func forwardMessageToWebhook(ctx context.Context, client *whatsmeow.Client, evt *events.Message) error {
	if evt != nil && evt.Info.IsFromMe && !config.WhatsappWebhookIncludeOutgoing {
		logrus.Debugf("Skipping outgoing webhook for message %s", evt.Info.ID)
		return nil
	}
	webhookEvent, err := createWebhookEvent(ctx, client, evt)
	if err != nil {
		// Descartado de proposito: nao e' falha de envio, entao nao entra no log
		// de erro nem no contador de tentativas.
		if errors.Is(err, errEventoDescartado) {
			return nil
		}
		return err
	}

	payload := map[string]any{
		"Event":    webhookEvent.Event,
		"DeviceID": webhookEvent.DeviceID,
		"Payload":  webhookEvent.Payload,
	}

	// Always use the internal Event type for filtering and consistency
	return forwardPayloadToConfiguredWebhooks(ctx, payload, webhookEvent.Event)
}

func isReactionMessage(evt *events.Message) bool {
	if evt == nil || evt.Message == nil {
		return false
	}

	return utils.UnwrapMessage(evt.Message).GetReactionMessage() != nil
}

func createWebhookEvent(ctx context.Context, client *whatsmeow.Client, evt *events.Message) (*WebhookEvent, error) {
	webhookEvent := &WebhookEvent{
		Event:   EventTypeMessage,
		Payload: make(map[string]any),
	}

	// Set DeviceID
	if client != nil && client.Store != nil && client.Store.ID != nil {
		deviceJID := NormalizeJIDFromLID(ctx, client.Store.ID.ToNonAD(), client)
		webhookEvent.DeviceID = deviceJID.ToNonAD().String()
	}

	// Determine event type and build payload
	eventType, payload, err := buildEventPayload(ctx, client, evt)
	if err != nil {
		return nil, err
	}
	// Evento sem tipo reconhecido: nao vira webhook (ver errEventoDescartado).
	if eventType == "" {
		return nil, errEventoDescartado
	}

	webhookEvent.Event = eventType
	webhookEvent.Payload = payload

	return webhookEvent, nil
}

func buildEventPayload(ctx context.Context, client *whatsmeow.Client, evt *events.Message) (string, map[string]any, error) {
	payload := make(map[string]any)

	msg := utils.UnwrapMessage(evt.Message)

	// WhatsApp clients (especially LID-migrated accounts on recent app builds)
	// often wrap messages in a SecretEncryptedMessage envelope. Decrypt those
	// here using whatsmeow's helper to access the inner message content.
	if sem := msg.GetSecretEncryptedMessage(); sem != nil && client != nil {
		if decrypted, err := client.DecryptSecretEncryptedMessage(ctx, evt); err != nil {
			logrus.Warnf("Failed to decrypt SecretEncryptedMessage for %s: %v", evt.Info.ID, err)
		} else if decrypted != nil {
			msg = utils.UnwrapMessage(decrypted)
		}
	}

	// Interactive replies from LID-migrated accounts can arrive with the
	// payload nested one level deeper than the generic unwrap reaches. Dig for
	// the reply explicitly so the selection is never lost.
	if reply := utils.FindInteractiveReply(msg); reply != nil {
		msg = reply
	} else if evt.RawMessage != nil && evt.RawMessage != evt.Message {
		// whatsmeow keeps the untouched protobuf in RawMessage. Button taps on
		// LID accounts have been observed arriving with an emptied Message
		// while the NativeFlow response is still intact in RawMessage, so fall
		// back to it rather than reporting an empty "Unknown" event.
		if rawReply := utils.FindInteractiveReply(evt.RawMessage); rawReply != nil {
			logrus.Debugf("[INTERACTIVE] recovered reply from RawMessage for %s", evt.Info.ID)
			msg = rawReply
		} else if isEmptyMessage(msg) {
			if rawUnwrapped := utils.UnwrapMessage(evt.RawMessage); !isEmptyMessage(rawUnwrapped) {
				logrus.Debugf("[INTERACTIVE] falling back to RawMessage for %s", evt.Info.ID)
				msg = rawUnwrapped
			}
		}
	}

	// Determine general message type (e.g., Message, LinkMessage, StatusResponseMessage)
	messageType := getMessagePascalType(msg)
	payload["Type"] = messageType

	// An unrecognised message means a field we do not handle yet. Log the field
	// names present in the protobuf so the gap can be identified from the logs
	// instead of guessing. Only runs in debug mode and only for Unknown.
	if messageType == unknownMessageType && config.AppDebug {
		logrus.Warnf("[UNKNOWN_MESSAGE] id=%s msgFields=%v rawFields=%v retries=%d unavailableReq=%q",
			evt.Info.ID,
			populatedMessageFields(msg),
			populatedMessageFields(evt.RawMessage),
			evt.RetryCount,
			evt.UnavailableRequestID,
		)
	}

	// If it's a Status Reply Message, extract specific quoted status details
	if messageType == "StatusResponseMessage" {
		if quotedMsgInfo := utils.ExtractContextInfo(msg); quotedMsgInfo != nil && quotedMsgInfo.GetQuotedMessage() != nil {
			// It's a reply to a status
			payload["QuotedStatusID"] = quotedMsgInfo.GetStanzaID()     // ID of the status message being replied to
			payload["QuotedStatusSender"] = quotedMsgInfo.GetParticipant() // Original sender of the status

			// Extract original status message content if available
			quotedMsg := quotedMsgInfo.GetQuotedMessage()
			if quotedMsg.GetExtendedTextMessage() != nil {
				payload["QuotedStatusText"] = quotedMsg.GetExtendedTextMessage().GetText()
				if quotedMsg.GetExtendedTextMessage().GetTitle() != "" {
					payload["QuotedStatusTitle"] = quotedMsg.GetExtendedTextMessage().GetTitle()
				}
				if quotedMsg.GetExtendedTextMessage().GetDescription() != "" {
					payload["QuotedStatusDescription"] = quotedMsg.GetExtendedTextMessage().GetDescription()
				}
			} else if quotedMsg.GetConversation() != "" {
				payload["QuotedStatusText"] = quotedMsg.GetConversation()
			} else if media := quotedMsg.GetImageMessage(); media != nil {
				payload["QuotedStatusType"] = "ImageStatus"
				payload["QuotedStatusCaption"] = media.GetCaption()
			} else if media := quotedMsg.GetVideoMessage(); media != nil {
				payload["QuotedStatusType"] = "VideoStatus"
				payload["QuotedStatusCaption"] = media.GetCaption()
			}
		}
	}

	// Common fields for all message types
	payload["ID"] = evt.Info.ID
	payload["Timestamp"] = evt.Info.Timestamp.Format(time.RFC3339)
	payload["IsFromMe"] = evt.Info.IsFromMe
	payload["IsGroup"] = evt.Info.Chat.Server == types.GroupServer

	// Build from/from_lid fields
	buildFromFields(ctx, client, evt, payload)

	// Set FromName (pushname)
	if pushname := evt.Info.PushName; pushname != "" {
		payload["FromName"] = pushname
	}

	// Check for protocol messages (revoke, edit)
	if protocolMessage := msg.GetProtocolMessage(); protocolMessage != nil {
		protocolType := protocolMessage.GetType().String()

		switch protocolType {
		case "REVOKE":
			payload["Type"] = MessageTypeRevoked
			if key := protocolMessage.GetKey(); key != nil {
				payload["RevokedMessageID"] = key.GetID()
				payload["RevokedFromMe"] = key.GetFromMe()
				if key.GetRemoteJID() != "" {
					payload["RevokedChat"] = key.GetRemoteJID()
				}
			}
			return EventTypeMessageRevoked, payload, nil

		case "MESSAGE_EDIT":
			if key := protocolMessage.GetKey(); key != nil {
				payload["OriginalMessageID"] = key.GetID()
			}
			if editedMessage := protocolMessage.GetEditedMessage(); editedMessage != nil {
				if editedText := editedMessage.GetExtendedTextMessage(); editedText != nil {
					payload["Body"] = editedText.GetText()
				} else if editedConv := editedMessage.GetConversation(); editedConv != "" {
					payload["Body"] = editedConv
				}
			}
			return EventTypeMessageEdited, payload, nil
		}
	}

	// Check for reaction message
	if reactionMessage := msg.GetReactionMessage(); reactionMessage != nil {
		payload["Reaction"] = reactionMessage.GetText()
		if key := reactionMessage.GetKey(); key != nil {
			payload["ReactedMessageID"] = key.GetID()
		}
		payload["Type"] = "ReactionMessage"
		return EventTypeMessageReaction, payload, nil
	}

	// Check for poll vote
	if pollUpdate := msg.GetPollUpdateMessage(); pollUpdate != nil {
		originalMsgID := pollUpdate.GetPollCreationMessageKey().GetID()
		payload["OriginalMessageID"] = originalMsgID
		payload["Type"] = "PollResponseMessage"

		pollData, found := pollstore.DefaultPollStore.GetPoll(originalMsgID)
		if !found || pollData.EncKey == nil {
			logrus.Warnf("Original poll message %s or its encKey not found in store, cannot decrypt votes", originalMsgID)
			payload["Votes"] = "could not decrypt, original poll data not found"
		} else {
			decryptedVote, err := manualDecryptPollVote(&evt.Info, pollUpdate, pollData.EncKey)
			if err != nil {
				logrus.Errorf("could not manually decrypt poll vote for message %s: %v", originalMsgID, err)
				payload["Votes"] = fmt.Sprintf("could not decrypt, decryption failed: %v", err)
			} else {
				selectedHashes := make(map[string]struct{})
				for _, hash := range decryptedVote.GetSelectedOptions() {
					selectedHashes[hex.EncodeToString(hash)] = struct{}{}
				}

				var decryptedVotes []string
				for _, option := range pollData.Options {
					hash := sha256.Sum256([]byte(option))
					hashStr := hex.EncodeToString(hash[:])
					if _, ok := selectedHashes[hashStr]; ok {
						decryptedVotes = append(decryptedVotes, option)
					}
				}
				payload["PollQuestion"] = pollData.Question
				payload["PollOptions"] = pollData.Options
				payload["PollVotes"] = decryptedVotes
			}
		}
		return EventTypeMessagePollVote, payload, nil
	}

	// Mensagem sem tipo reconhecido: nao vai para o webhook. O consumidor
	// recebia "Type": "Unknown" sem nada que desse para usar (na pratica,
	// recibos de entrega/leitura, presenca e sincronizacao de grupo chegavam
	// por aqui). Quem descarta e' a origem, nao o aplicativo.
	if messageType == unknownMessageType {
		logrus.Debugf("Skipping webhook for untyped message %s", evt.Info.ID)
		return "", nil, errEventoDescartado
	}

	// Regular message - build body and media fields
	if err := buildMessageBody(ctx, client, evt, msg, payload); err != nil {
		return "", nil, err
	}

	// Add optional fields
	if err := buildOptionalFields(ctx, client, evt, msg, payload); err != nil {
		return "", nil, err
	}

	if messageType == "StatusResponseMessage" {
		return EventTypeStatusResponseMessage, payload, nil
	}

	return EventTypeMessage, payload, nil
}

func getMessagePascalType(msg *waE2E.Message) string {
	if ci := utils.ExtractContextInfo(msg); ci != nil && ci.GetRemoteJID() == "status@broadcast" {
		return "StatusResponseMessage"
	}
	switch {
	case msg.GetExtendedTextMessage() != nil:
		extendedText := msg.GetExtendedTextMessage()
		if extendedText != nil {
			// Check for link preview via Title/Description directly on ExtendedTextMessage
			if extendedText.GetTitle() != "" || extendedText.GetDescription() != "" {
				return "LinkMessage"
			}
		}
		return "Message" // Default for ExtendedTextMessage without link preview
	case msg.GetConversation() != "":
		return "Message"
	case msg.GetImageMessage() != nil:
		return "ImageMessage"
	case msg.GetVideoMessage() != nil:
		return "VideoMessage"
	case msg.GetAudioMessage() != nil:
		return "AudioMessage"
	case msg.GetDocumentMessage() != nil:
		return "DocumentMessage"
	case msg.GetStickerMessage() != nil:
		return "StickerMessage"
	case msg.GetPollCreationMessage() != nil:
		return "PollMessage"
	case msg.GetContactMessage() != nil:
		return "ContactMessage"
	case msg.GetLocationMessage() != nil:
		return "LocationMessage"
	case msg.GetLiveLocationMessage() != nil: // Added missing case
		return "LiveLocationMessage"
	case msg.GetPtvMessage() != nil:
		return "VideoNoteMessage"
	// Content variants that used to fall through to "Unknown", leaving group
	// webhooks with an untyped payload (albums, invites, catalog, edits...).
	case msg.GetAlbumMessage() != nil:
		return "AlbumMessage"
	case msg.GetEventMessage() != nil:
		return "EventMessage"
	case msg.GetEventInviteMessage() != nil:
		return "EventInviteMessage"
	case msg.GetGroupInviteMessage() != nil:
		return "GroupInviteMessage"
	case msg.GetNewsletterAdminInviteMessage() != nil:
		return "NewsletterAdminInviteMessage"
	case msg.GetPollAddOptionMessage() != nil:
		return "PollAddOptionMessage"
	case msg.GetPollResultSnapshotMessage() != nil:
		return "PollResultSnapshotMessage"
	case msg.GetStickerPackMessage() != nil:
		return "StickerPackMessage"
	case msg.GetCommentMessage() != nil:
		return "CommentMessage"
	case msg.GetPinInChatMessage() != nil:
		return "PinInChatMessage"
	case msg.GetKeepInChatMessage() != nil:
		return "KeepInChatMessage"
	case msg.GetOrderMessage() != nil:
		return "OrderMessage"
	case msg.GetProductMessage() != nil:
		return "ProductMessage"
	case msg.GetInvoiceMessage() != nil:
		return "InvoiceMessage"
	case msg.GetContactsArrayMessage() != nil:
		return "ContactsArrayMessage"
	case msg.GetEncReactionMessage() != nil:
		return "EncReactionMessage"
	case msg.GetMusicMessage() != nil:
		return "MusicMessage"
	case msg.GetScheduledCallCreationMessage() != nil:
		return "ScheduledCallCreationMessage"
	case msg.GetPlaceholderMessage() != nil:
		return "PlaceholderMessage"
	// LID-migrated accounts wrap content in SecretEncryptedMessage. When the
	// decryption failed (or was not possible), reporting the envelope at least
	// tells the consumer what happened instead of a bare "Unknown".
	case msg.GetSecretEncryptedMessage() != nil:
		return "SecretEncryptedMessage"
	// Carousel replies use reserved card IDs; ordinary interactive replies remain unchanged.
	case carouselReplyIndex(msg) > 0:
		return "CarouselResponseMessage"
	// Replies to interactive messages. Checked before the outgoing variants so
	// a tap is never reported as a new buttons/list message.
	case msg.GetInteractiveResponseMessage() != nil,
		msg.GetButtonsResponseMessage() != nil,
		msg.GetTemplateButtonReplyMessage() != nil:
		return "ButtonsResponseMessage"
	case msg.GetListResponseMessage() != nil:
		return "ListResponseMessage"
	// Interactive messages we sent ourselves (echoed back by the server).
	case msg.GetInteractiveMessage() != nil, msg.GetButtonsMessage() != nil:
		return "ButtonsMessage"
	case msg.GetListMessage() != nil:
		return "ListMessage"
	case msg.GetTemplateMessage() != nil:
		return "TemplateMessage"
	default:
		// UnwrapMessage deliberately keeps genuine documents wrapped in
		// DocumentWithCaptionMessage (guarded by TestUnwrapKeepsRealDocuments).
		// Type those by the content they carry instead of reporting "Unknown".
		if dwc := msg.GetDocumentWithCaptionMessage(); dwc != nil && dwc.GetMessage() != nil {
			if inner := getMessagePascalType(dwc.GetMessage()); inner != unknownMessageType {
				return inner
			}
		}
		return unknownMessageType
	}
}

func buildFromFields(ctx context.Context, client *whatsmeow.Client, evt *events.Message, payload map[string]any) {
	chatJID := evt.Info.Chat.ToNonAD()
	if chatJID.Server == "lid" {
		payload["ChatLid"] = chatJID.String()
		chatJID = NormalizeJIDFromLID(ctx, chatJID, client).ToNonAD()
	}
	payload["ChatID"] = chatJID.String()

	senderJID := evt.Info.Sender
	if senderJID.Server == "lid" {
		payload["FromLid"] = senderJID.ToNonAD().String()
	}

	normalizedSenderJID := NormalizeJIDFromLID(ctx, senderJID, client)
	payload["From"] = normalizedSenderJID.ToNonAD().String()

	// Add group name for group messages
	if chatJID.Server == types.GroupServer {
		groupInfo, err := client.GetGroupInfo(ctx, chatJID)
		if err == nil && groupInfo != nil {
			payload["GroupName"] = groupInfo.Name
		}
	}
}

func buildMessageBody(ctx context.Context, client *whatsmeow.Client, evt *events.Message, msg *waE2E.Message, payload map[string]any) error {
	message := utils.BuildEventMessageFrom(evt, msg)

	// Replace LID mentions with phone numbers in text
	if message.Text != "" && client != nil && client.Store != nil && client.Store.LIDs != nil {
		tags := reMention.FindAllString(message.Text, -1)
		tagsMap := make(map[string]bool)
		for _, tag := range tags {
			tagsMap[tag] = true
		}
		for tag := range tagsMap {
			lid, err := types.ParseJID(tag[1:] + "@lid")
			if err != nil {
				logrus.Errorf("Error when parse jid: %v", err)
			} else {
				pn, err := client.Store.LIDs.GetPNForLID(ctx, lid)
				if err != nil {
					logrus.Errorf("Error when get pn for lid %s: %v", lid.ToNonAD().String(), err)
				}
				if !pn.IsEmpty() {
					message.Text = strings.Replace(message.Text, tag, fmt.Sprintf("@%s", pn.User), -1)
				}
			}
		}
		payload["Body"] = message.Text
	} else if message.Text != "" {
		payload["Body"] = message.Text
	}

	// Fallback: extract caption from media messages if no text Body was set
	if _, hasBody := payload["Body"]; !hasBody {
		msg := utils.UnwrapMessage(evt.Message)
		if caption := utils.ExtractMediaCaption(msg); caption != "" {
			payload["Body"] = caption
		}
	}

	// Add reply context if present
	if message.RepliedId != "" {
		payload["RepliedToID"] = message.RepliedId
		if payload["Type"] != "StatusResponseMessage" && payload["Type"] != "CarouselResponseMessage" {
			payload["Type"] = "QuoteMessage"
		}
	}
	if message.QuotedMessage != "" {
		payload["QuotedBody"] = message.QuotedMessage
	}

	if body, ok := payload["Body"]; ok {
		payload["Message"] = body
	}

	return nil
}

func buildOptionalFields(ctx context.Context, client *whatsmeow.Client, evt *events.Message, msg *waE2E.Message, payload map[string]any) error {
	if evt.IsViewOnce {
		payload["ViewOnce"] = true
	}

	if utils.BuildForwarded(evt) {
		payload["Forwarded"] = true
	}

	if referral := utils.ExtractExternalAdReply(msg); referral != nil {
		payload["Referral"] = referral
	}

    if payload["Type"] == "LinkMessage" {
        if extendedText := msg.GetExtendedTextMessage(); extendedText != nil {
            if v := extendedText.GetTitle(); v != "" {
                payload["LinkTitle"] = v
            }
            if v := extendedText.GetDescription(); v != "" {
                payload["LinkDescription"] = v
            }

            // Try to get the high-quality image from the URL
            url := extendedText.GetMatchedText()
            if url != "" {
                meta, err := utils.GetMetaDataFromURL(url)
                if err == nil && len(meta.JPEGThumb) > 0 {
                    payload["LinkThumbnailBase64"] = base64.StdEncoding.EncodeToString(meta.JPEGThumb)
                    payload["LinkImageHighQuality"] = true
                }
            }
            
            // Fallback to WhatsApp's low-quality thumbnail if high-quality image wasn't found or added
            if _, exists := payload["LinkThumbnailBase64"]; !exists {
                if v := extendedText.GetJPEGThumbnail(); len(v) > 0 {
                    payload["LinkThumbnailBase64"] = base64.StdEncoding.EncodeToString(v)
                    payload["LinkImageHighQuality"] = false
                }
            }
        }
    }

	if err := buildMediaFields(ctx, client, msg, payload); err != nil {
		return err
	}

	buildOtherMessageTypes(msg, payload)

	return nil
}

func buildMediaFields(ctx context.Context, client *whatsmeow.Client, msg *waE2E.Message, payload map[string]any) error {
	if audioMedia := msg.GetAudioMessage(); audioMedia != nil {
		ext := ""
		if mt := audioMedia.GetMimetype(); mt != "" {
			if extensions, err := filepath.Match("*/*", mt); err == nil && extensions {
				// Fallback to basic extraction if needed, but let's use what we can
			}
		}
		
		payload["Extension"] = filepath.Ext(audioMedia.GetURL()) // Usually empty for WA URLs
		if mt := audioMedia.GetMimetype(); mt != "" {
			parts := strings.Split(mt, "/")
			if len(parts) > 1 {
				ext = "." + strings.Split(parts[1], ";")[0]
				payload["Extension"] = ext
			}
		}
		payload["FileSizeKB"] = float64(audioMedia.GetFileLength()) / 1024

		if config.WhatsappAutoDownloadMedia {
			extracted, err := utils.ExtractMedia(ctx, client, config.PathMedia, audioMedia)
			if err != nil {
				logrus.Errorf("Failed to download audio: %v", err)
				return pkgError.WebhookError(fmt.Sprintf("Failed to download audio: %v", err))
			}
			payload["Audio"] = extracted.MediaPath
		} else {
			payload["Audio"] = map[string]any{
				"URL": audioMedia.GetURL(),
			}
		}
	}

	if documentMedia := msg.GetDocumentMessage(); documentMedia != nil {
		payload["Extension"] = filepath.Ext(documentMedia.GetFileName())
		payload["FileSizeKB"] = float64(documentMedia.GetFileLength()) / 1024
		
		if config.WhatsappAutoDownloadMedia {
			extracted, err := utils.ExtractMedia(ctx, client, config.PathMedia, documentMedia)
			if err != nil {
				logrus.Errorf("Failed to download document: %v", err)
				return pkgError.WebhookError(fmt.Sprintf("Failed to download document: %v", err))
			}
			payload["Document"] = buildAutoDownloadPayload(extracted)
		} else {
			payload["Document"] = map[string]any{
				"URL":      documentMedia.GetURL(),
				"FileName": documentMedia.GetFileName(),
			}
		}
	}

	if imageMedia := msg.GetImageMessage(); imageMedia != nil {
		ext := ".jpg"
		if mt := imageMedia.GetMimetype(); mt != "" {
			parts := strings.Split(mt, "/")
			if len(parts) > 1 {
				ext = "." + strings.Split(parts[1], ";")[0]
			}
		}
		payload["Extension"] = ext
		payload["FileSizeKB"] = float64(imageMedia.GetFileLength()) / 1024

		if config.WhatsappAutoDownloadMedia {
			extracted, err := utils.ExtractMedia(ctx, client, config.PathMedia, imageMedia)
			if err != nil {
				logrus.Errorf("Failed to download image: %v", err)
				return pkgError.WebhookError(fmt.Sprintf("Failed to download image: %v", err))
			}
			payload["Image"] = buildAutoDownloadPayload(extracted)
		} else {
			payload["Image"] = map[string]any{
				"URL":     imageMedia.GetURL(),
				"Caption": imageMedia.GetCaption(),
			}
		}
	}

	if stickerMedia := msg.GetStickerMessage(); stickerMedia != nil {
		payload["Extension"] = ".webp"
		payload["FileSizeKB"] = float64(stickerMedia.GetFileLength()) / 1024
		
		if config.WhatsappAutoDownloadMedia {
			extracted, err := utils.ExtractMedia(ctx, client, config.PathMedia, stickerMedia)
			if err != nil {
				logrus.Errorf("Failed to download sticker: %v", err)
				return pkgError.WebhookError(fmt.Sprintf("Failed to download sticker: %v", err))
			}
			payload["Sticker"] = extracted.MediaPath
		} else {
			payload["Sticker"] = map[string]any{
				"URL": stickerMedia.GetURL(),
			}
		}
	}

	if videoMedia := msg.GetVideoMessage(); videoMedia != nil {
		ext := ".mp4"
		if mt := videoMedia.GetMimetype(); mt != "" {
			parts := strings.Split(mt, "/")
			if len(parts) > 1 {
				ext = "." + strings.Split(parts[1], ";")[0]
			}
		}
		payload["Extension"] = ext
		payload["FileSizeKB"] = float64(videoMedia.GetFileLength()) / 1024

		if config.WhatsappAutoDownloadMedia {
			extracted, err := utils.ExtractMedia(ctx, client, config.PathMedia, videoMedia)
			if err != nil {
				logrus.Errorf("Failed to download video: %v", err)
				return pkgError.WebhookError(fmt.Sprintf("Failed to download video: %v", err))
			}
			payload["Video"] = buildAutoDownloadPayload(extracted)
		} else {
			payload["Video"] = map[string]any{
				"URL":     videoMedia.GetURL(),
				"Caption": videoMedia.GetCaption(),
			}
		}
	}

	if ptvMedia := msg.GetPtvMessage(); ptvMedia != nil {
		payload["Extension"] = ".mp4"
		payload["FileSizeKB"] = float64(ptvMedia.GetFileLength()) / 1024
		
		if config.WhatsappAutoDownloadMedia {
			extracted, err := utils.ExtractMedia(ctx, client, config.PathMedia, ptvMedia)
			if err != nil {
				logrus.Errorf("Failed to download video note: %v", err)
				return pkgError.WebhookError(fmt.Sprintf("Failed to download video note: %v", err))
			}
			payload["VideoNote"] = buildAutoDownloadPayload(extracted)
		} else {
			payload["VideoNote"] = map[string]any{
				"URL":     ptvMedia.GetURL(),
				"Caption": ptvMedia.GetCaption(),
			}
		}
	}

	return nil
}

// buildAutoDownloadPayload builds the media payload for auto-downloaded media.
// Returns just the path string if no caption (backward compatible), or a map with path+caption.
func buildAutoDownloadPayload(extracted utils.ExtractedMedia) any {
	if extracted.Caption != "" {
		return map[string]any{
			"Path":    extracted.MediaPath,
			"Caption": extracted.Caption,
		}
	}
	return extracted.MediaPath
}

func buildOtherMessageTypes(msg *waE2E.Message, payload map[string]any) {
	if contactMessage := msg.GetContactMessage(); contactMessage != nil {
		payload["Contact"] = buildWebhookContactPayload(contactMessage)
	}

	if contactsArrayMessage := msg.GetContactsArrayMessage(); contactsArrayMessage != nil {
		payload["ContactsArray"] = buildWebhookContactsArrayPayload(contactsArrayMessage.GetContacts())
	}

	if listMessage := msg.GetListMessage(); listMessage != nil {
		payload["List"] = listMessage
		payload["ListSent"] = buildSentListPayload(listMessage)
	}

	// Interactive message we sent: expose the buttons in a flat, readable shape
	// so the webhook consumer can tell which options were offered.
	if interactive := msg.GetInteractiveMessage(); interactive != nil {
		payload["ButtonsSent"] = buildSentButtonsPayload(interactive)
	}

	if liveLocationMessage := msg.GetLiveLocationMessage(); liveLocationMessage != nil {
		payload["LiveLocation"] = liveLocationMessage
        payload["Latitude"] = liveLocationMessage.GetDegreesLatitude()
        payload["Longitude"] = liveLocationMessage.GetDegreesLongitude()
	}

	if locationMessage := msg.GetLocationMessage(); locationMessage != nil {
		payload["Location"] = locationMessage
        payload["Latitude"] = locationMessage.GetDegreesLatitude()
        payload["Longitude"] = locationMessage.GetDegreesLongitude()
	}

	if orderMessage := msg.GetOrderMessage(); orderMessage != nil {
		payload["Order"] = orderMessage
	}

	if pollCreation := msg.GetPollCreationMessage(); pollCreation != nil {
		var options []string
		for _, option := range pollCreation.GetOptions() {
			options = append(options, option.GetOptionName())
		}
		pollPayload := map[string]any{
			"Question": pollCreation.GetName(),
			"Options":  options,
			"EncKey":   msg.GetMessageContextInfo().GetMessageSecret(),
		}
		// Auto-close deadline, only present when the poll was created with one.
		// WhatsApp sends it in Unix milliseconds; the seconds variant is included
		// for convenience. Polls without a deadline keep the exact same payload.
		if endTime := pollCreation.GetEndTime(); endTime > 0 {
			pollPayload["EndTimeMillis"] = endTime
			pollPayload["EndTime"] = endTime / 1000
		}
		payload["Poll"] = pollPayload
	}

	buildInteractiveReplyFields(msg, payload)
	buildCarouselReplyFields(msg, payload)
}

// buildInteractiveReplyFields exposes which button or list row the user picked.
//
// Sending an interactive message is only half of the flow: without decoding the
// reply there is no way to know what the recipient chose. The three shapes are:
//
//   - InteractiveResponseMessage  → NativeFlow buttons (/send/buttons)
//   - ListResponseMessage         → list rows          (/send/list)
//   - ButtonsResponseMessage      → legacy buttons
//
// Each one populates a normalised "InteractiveReply" object so webhook
// consumers can read a single field regardless of the underlying format.
// buildSentButtonsPayload flattens the buttons of an outgoing interactive
// message so the webhook shows which options were offered, mirroring the way
// polls expose their options.
func buildSentButtonsPayload(interactive *waE2E.InteractiveMessage) map[string]any {
	sent := map[string]any{
		"Body": interactive.GetBody().GetText(),
	}
	if footer := interactive.GetFooter().GetText(); footer != "" {
		sent["Footer"] = footer
	}
	if title := interactive.GetHeader().GetTitle(); title != "" {
		sent["Title"] = title
	}

	nativeFlow := interactive.GetNativeFlowMessage()
	if nativeFlow == nil {
		return sent
	}

	buttons := make([]map[string]any, 0, len(nativeFlow.GetButtons()))
	for _, button := range nativeFlow.GetButtons() {
		entry := map[string]any{"Name": button.GetName()}

		// The button label and id live inside a JSON blob; decode it so the
		// consumer does not have to.
		var params map[string]any
		if raw := button.GetButtonParamsJSON(); raw != "" {
			entry["ParamsJSON"] = raw
			if json.Unmarshal([]byte(raw), &params) == nil {
				if id, ok := params["id"].(string); ok {
					entry["ID"] = id
				}
				if text, ok := params["display_text"].(string); ok {
					entry["Title"] = text
				}
				if url, ok := params["url"].(string); ok {
					entry["URL"] = url
				}
				if phone, ok := params["phone_number"].(string); ok {
					entry["PhoneNumber"] = phone
				}
				if code, ok := params["copy_code"].(string); ok {
					entry["CopyCode"] = code
				}
			}
		}
		buttons = append(buttons, entry)
	}

	sent["Buttons"] = buttons
	sent["ButtonsCount"] = len(buttons)
	return sent
}

// buildSentListPayload flattens the sections and rows of an outgoing list.
func buildSentListPayload(list *waE2E.ListMessage) map[string]any {
	sent := map[string]any{
		"Description": list.GetDescription(),
		"ButtonText":  list.GetButtonText(),
	}
	if title := list.GetTitle(); title != "" {
		sent["Title"] = title
	}
	if footer := list.GetFooterText(); footer != "" {
		sent["Footer"] = footer
	}

	totalRows := 0
	sections := make([]map[string]any, 0, len(list.GetSections()))
	for _, section := range list.GetSections() {
		rows := make([]map[string]any, 0, len(section.GetRows()))
		for _, row := range section.GetRows() {
			entry := map[string]any{
				"RowID": row.GetRowID(),
				"Title": row.GetTitle(),
			}
			if description := row.GetDescription(); description != "" {
				entry["Description"] = description
			}
			rows = append(rows, entry)
			totalRows++
		}
		sections = append(sections, map[string]any{
			"Title": section.GetTitle(),
			"Rows":  rows,
		})
	}

	sent["Sections"] = sections
	sent["RowsCount"] = totalRows
	return sent
}

func buildInteractiveReplyFields(msg *waE2E.Message, payload map[string]any) {
	// NativeFlow buttons: the selection travels as a JSON blob whose "id"
	// matches the id supplied when the button was created.
	if interactiveResponse := msg.GetInteractiveResponseMessage(); interactiveResponse != nil {
		reply := map[string]any{"Type": "buttons"}

		if nativeFlow := interactiveResponse.GetNativeFlowResponseMessage(); nativeFlow != nil {
			paramsJSON := nativeFlow.GetParamsJSON()
			reply["Name"] = nativeFlow.GetName()
			reply["ParamsJSON"] = paramsJSON

			// Best effort: surface the button id/text without forcing the
			// consumer to parse the blob themselves.
			var params map[string]any
			if paramsJSON != "" && json.Unmarshal([]byte(paramsJSON), &params) == nil {
				if id, ok := params["id"].(string); ok {
					reply["SelectedID"] = id
				}
				if displayText, ok := params["display_text"].(string); ok {
					reply["SelectedText"] = displayText
				}
			}
		}

		if body := interactiveResponse.GetBody(); body != nil {
			reply["Body"] = body.GetText()
		}

		payload["InteractiveReply"] = reply
	}

	// List selection: SelectedRowID is the row_id supplied when the list was built.
	if listResponse := msg.GetListResponseMessage(); listResponse != nil {
		reply := map[string]any{
			"Type":  "list",
			"Title": listResponse.GetTitle(),
		}
		if singleSelect := listResponse.GetSingleSelectReply(); singleSelect != nil {
			selectedID := singleSelect.GetSelectedRowID()
			reply["SelectedID"] = selectedID
			// Navigation rows are not customer choices; flag them so consumers
			// can filter them out with a single condition.
			reply["IsPagination"] = strings.HasPrefix(selectedID, domainSend.PaginationRowPrefix)
		}
		if description := listResponse.GetDescription(); description != "" {
			reply["Description"] = description
		}
		payload["ListReply"] = reply
		if _, exists := payload["InteractiveReply"]; !exists {
			payload["InteractiveReply"] = reply
		}
	}

	// Clients that render a NativeFlow button in the older template style
	// answer with TemplateButtonReply instead of InteractiveResponse. The tap
	// carries the same id defined when sending, so it maps onto the same
	// normalised shape and callers need no special handling.
	if templateReply := msg.GetTemplateButtonReplyMessage(); templateReply != nil {
		reply := map[string]any{
			"Type":          "buttons",
			"SelectedID":    templateReply.GetSelectedID(),
			"SelectedIndex": templateReply.GetSelectedIndex(),
		}
		if text := templateReply.GetSelectedDisplayText(); text != "" {
			reply["SelectedText"] = text
		}

		// The quoted context points back at the message that offered the
		// buttons, which lets consumers correlate the tap with its origin.
		if ctxInfo := templateReply.GetContextInfo(); ctxInfo != nil {
			if stanzaID := ctxInfo.GetStanzaID(); stanzaID != "" {
				reply["RepliedToID"] = stanzaID
			}
		}

		payload["ButtonsReply"] = reply
		if _, exists := payload["InteractiveReply"]; !exists {
			payload["InteractiveReply"] = reply
		}
	}

	// Legacy buttons kept for completeness: older clients answer this way.
	if buttonsResponse := msg.GetButtonsResponseMessage(); buttonsResponse != nil {
		reply := map[string]any{
			"Type":       "buttons_legacy",
			"SelectedID": buttonsResponse.GetSelectedButtonID(),
		}
		if displayText := buttonsResponse.GetSelectedDisplayText(); displayText != "" {
			reply["SelectedText"] = displayText
		}
		payload["ButtonsReply"] = reply
		if _, exists := payload["InteractiveReply"]; !exists {
			payload["InteractiveReply"] = reply
		}
	}
}

func buildWebhookContactPayload(contact *waE2E.ContactMessage) webhookContactPayload {
	if contact == nil {
		return webhookContactPayload{}
	}

	vcard := contact.GetVcard()
	return webhookContactPayload{
		DisplayName: contact.GetDisplayName(),
		VCard:       vcard,
		PhoneNumber: utils.ExtractPhoneFromVCard(vcard),
	}
}

func buildWebhookContactsArrayPayload(contacts []*waE2E.ContactMessage) []webhookContactPayload {
	result := make([]webhookContactPayload, 0, len(contacts))
	for _, contact := range contacts {
		if contact == nil {
			continue
		}
		result = append(result, buildWebhookContactPayload(contact))
	}
	return result
}

// populatedMessageFields lists the protobuf fields actually set on a message.
// Used to diagnose payloads that fall through to "Unknown": the field names
// reveal exactly which message variant is missing from getMessagePascalType.
func populatedMessageFields(msg *waE2E.Message) []string {
	if msg == nil {
		return nil
	}

	var fields []string
	msg.ProtoReflect().Range(func(fd protoreflect.FieldDescriptor, _ protoreflect.Value) bool {
		fields = append(fields, string(fd.Name()))
		return true
	})
	return fields
}

// isEmptyMessage reports whether every field of the protobuf is unset, apart
// from MessageContextInfo which travels on almost every message and carries no
// content of its own. An empty message means the real payload is elsewhere.
func isEmptyMessage(msg *waE2E.Message) bool {
	if msg == nil {
		return true
	}

	empty := true
	msg.ProtoReflect().Range(func(fd protoreflect.FieldDescriptor, _ protoreflect.Value) bool {
		if fd.Name() == "messageContextInfo" {
			return true // keep scanning
		}
		empty = false
		return false // stop at the first real field
	})
	return empty
}
