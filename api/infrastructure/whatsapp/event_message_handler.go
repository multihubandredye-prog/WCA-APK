package whatsapp

import (
	"context"
	"fmt"
	"strings"
	"time"

	"github.com/multihubandredye-prog/WCA-APK/api/config"
	domainChatStorage "github.com/multihubandredye-prog/WCA-APK/api/domains/chatstorage"
	"github.com/multihubandredye-prog/WCA-APK/api/infrastructure/pollstore"
	"github.com/multihubandredye-prog/WCA-APK/api/pkg/utils"
	"github.com/sirupsen/logrus"
	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

func handleMessage(ctx context.Context, evt *events.Message, chatStorageRepo domainChatStorage.IChatStorageRepository, client *whatsmeow.Client) {
	// Log message metadata
	metaParts := buildMessageMetaParts(evt)
	log.Infof("Received message %s from %s (%s): %+v",
		evt.Info.ID,
		evt.Info.SourceString(),
		strings.Join(metaParts, ", "),
		evt.Message,
	)

	// Materialize SecretEncryptedMessage envelopes (sent by recent LID-migrated
	// WhatsApp clients) into their inner legacy form.
	evt = materializeSecretMessage(ctx, evt, client)

	if isReactionMessage(evt) {
		if err := chatStorageRepo.CreateReaction(ctx, evt); err != nil {
			log.Errorf("Failed to store incoming reaction %s: %v", evt.Info.ID, err)
		}

		handleWebhookForward(ctx, evt, client)
		return
	}

	if err := chatStorageRepo.CreateMessage(ctx, evt); err != nil {
		// Log storage errors to avoid silent failures that could lead to data loss
		log.Errorf("Failed to store incoming message %s: %v", evt.Info.ID, err)
	}

	// Handle poll creation message if present
	handlePollCreationMessage(ctx, evt, client)

	// Handle image message if present
	handleImageMessage(ctx, evt, client)

	// Trigger cleanup if message has media
	msg := utils.UnwrapMessage(evt.Message)
	if utils.ExtractMediaCaption(msg) != "" || msg.GetImageMessage() != nil || msg.GetVideoMessage() != nil || msg.GetAudioMessage() != nil || msg.GetDocumentMessage() != nil {
		RunMediaCleanup()
	}

	// Auto-mark message as read if configured
	handleAutoMarkRead(ctx, evt, client)

	// Handle auto-reply if configured
	handleAutoReply(ctx, evt, chatStorageRepo, client)

	// A tap on a "see more" row is navigation, not a customer choice: send the
	// next page and forward the event so the caller can track navigation.
	if pagination := HandleListPagination(ctx, evt, client); pagination != nil {
		handleWebhookForwardWithPagination(ctx, evt, client, pagination)
		return
	}

	// Forward to webhook if configured
	handleWebhookForward(ctx, evt, client)
}

func buildMessageMetaParts(evt *events.Message) []string {
	metaParts := []string{
		fmt.Sprintf("pushname: %s", evt.Info.PushName),
		fmt.Sprintf("timestamp: %s", evt.Info.Timestamp),
	}
	if evt.Info.Type != "" {
		metaParts = append(metaParts, fmt.Sprintf("type: %s", evt.Info.Type))
	}
	if evt.Info.Category != "" {
		metaParts = append(metaParts, fmt.Sprintf("category: %s", evt.Info.Category))
	}
	if evt.IsViewOnce {
		metaParts = append(metaParts, "view once")
	}
	return metaParts
}

func handleImageMessage(ctx context.Context, evt *events.Message, client *whatsmeow.Client) {
	if !config.WhatsappAutoDownloadMedia {
		return
	}
	if client == nil {
		return
	}
	if img := evt.Message.GetImageMessage(); img != nil {
		if extracted, err := utils.ExtractMedia(ctx, client, config.PathStorages, img); err != nil {
			log.Errorf("Failed to download image: %v", err)
		} else {
			log.Infof("Image downloaded to %s", extracted.MediaPath)
		}
	}
}

func handleAutoMarkRead(ctx context.Context, evt *events.Message, client *whatsmeow.Client) {
	// Only mark read if auto-mark read is enabled and message is incoming
	if !config.WhatsappAutoMarkRead || evt.Info.IsFromMe {
		return
	}

	if client == nil {
		return
	}

	// Mark the message as read
	messageIDs := []types.MessageID{evt.Info.ID}
	timestamp := time.Now()
	chat := evt.Info.Chat
	sender := evt.Info.Sender

	if err := client.MarkRead(ctx, messageIDs, timestamp, chat, sender); err != nil {
		log.Warnf("Failed to mark message %s as read: %v", evt.Info.ID, err)
	} else {
		log.Debugf("Marked message %s as read", evt.Info.ID)
	}
}

// materializeSecretMessage decrypts a SecretEncryptedMessage envelope
// into its inner form so downstream consumers can rely on the standard message
// structure. Returns the original event when no envelope is present, when the
// client is nil, or when decryption fails — preserving existing behavior.
func materializeSecretMessage(ctx context.Context, evt *events.Message, client *whatsmeow.Client) *events.Message {
	if evt == nil || evt.Message == nil || client == nil {
		return evt
	}
	msg := utils.UnwrapMessage(evt.Message)
	sem := msg.GetSecretEncryptedMessage()
	if sem == nil {
		return evt
	}
	decrypted, err := client.DecryptSecretEncryptedMessage(ctx, evt)
	if err != nil {
		targetID := ""
		if k := sem.GetTargetMessageKey(); k != nil {
			targetID = k.GetID()
		}
		log.Warnf("Failed to decrypt SecretEncryptedMessage for %s (target=%s): %v", evt.Info.ID, targetID, err)
		return evt
	}
	if decrypted == nil {
		return evt
	}
	cloned := *evt
	cloned.Message = decrypted
	return &cloned
}

func handleWebhookForward(ctx context.Context, evt *events.Message, client *whatsmeow.Client) {
	msg := utils.UnwrapMessage(evt.Message)

	// Skip echo webhooks if we've already triggered a manual webhook for this message
	if evt.Info.IsFromMe && IsMessageRecentlySent(evt.Info.ID) {
		log.Debugf("Skipping echo webhook for %s (recently sent via API)", evt.Info.ID)
		return
	}

	// Special case: always allow poll updates (votes) even if they are from me.
	// This ensures self-votes are captured in the webhook.
	isPollUpdate := msg.GetPollUpdateMessage() != nil

	// Skip webhook for protocol messages that are internal sync messages
	if protocolMessage := msg.GetProtocolMessage(); protocolMessage != nil && !isPollUpdate {
		protocolType := protocolMessage.GetType().String()
		// Only allow REVOKE and MESSAGE_EDIT through - skip all other protocol messages
		// (HISTORY_SYNC_NOTIFICATION, APP_STATE_SYNC_KEY_SHARE, EPHEMERAL_SYNC_RESPONSE, etc.)
		switch protocolType {
		case "REVOKE", "MESSAGE_EDIT":
			// These are meaningful user actions, allow webhook
		default:
			log.Debugf("Skipping webhook for protocol message type: %s", protocolType)
			return
		}
	}

	if (len(config.WhatsappWebhook) > 0 || config.ChatwootEnabled) &&
		!strings.Contains(evt.Info.SourceString(), "broadcast") {
		// Forward all messages, including from me (outgoing/self-votes)
		go func(e *events.Message, c *whatsmeow.Client) {
			webhookCtx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
			defer cancel()
			if err := forwardMessageToWebhook(webhookCtx, c, e); err != nil {
				logrus.Error("Failed forward to webhook: ", err)
			}
		}(evt, client)
	}
}

func handlePollCreationMessage(ctx context.Context, evt *events.Message, client *whatsmeow.Client) {
	msg := utils.UnwrapMessage(evt.Message)
	if pollCreation := msg.GetPollCreationMessage(); pollCreation != nil {
		var options []string
		for _, option := range pollCreation.GetOptions() {
			options = append(options, option.GetOptionName())
		}
		pollData := pollstore.PollData{
			Question: pollCreation.GetName(),
			Options:  options,
			EncKey:   msg.GetMessageContextInfo().GetMessageSecret(),
		}
		pollstore.DefaultPollStore.SavePoll(evt.Info.ID, pollData)
		log.Infof("Poll metadata saved for %s", evt.Info.ID)
		// Auto-close deadline, when the poll was created with one.
		if endTime := pollCreation.GetEndTime(); endTime > 0 {
			log.Infof("Poll %s closes automatically at %s (endTime=%d, Unix milliseconds)",
				evt.Info.ID, time.UnixMilli(endTime).Format(time.RFC3339), endTime)
		}
	}
}

// handleWebhookForwardWithPagination forwards a navigation tap together with
// the page it produced.
func handleWebhookForwardWithPagination(_ context.Context, evt *events.Message, client *whatsmeow.Client, result *PaginationResult) {
	if len(config.WhatsappWebhook) == 0 && !config.ChatwootEnabled {
		return
	}
	if strings.Contains(evt.Info.SourceString(), "broadcast") {
		return
	}

	go func(e *events.Message, c *whatsmeow.Client, r *PaginationResult) {
		webhookCtx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
		defer cancel()
		if err := forwardMessageToWebhookWithPagination(webhookCtx, c, e, r); err != nil {
			logrus.Error("Failed forward pagination to webhook: ", err)
		}
	}(evt, client, result)
}
