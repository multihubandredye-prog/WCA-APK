package whatsapp

import (
	"context"
	"errors"
	"testing"
	"time"

	"github.com/multihubandredye-prog/WCA-APK/api/config"
	"github.com/stretchr/testify/assert"
	"go.mau.fi/whatsmeow/proto/waCommon"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
)

func TestBuildEventPayloadIncludesIsFromMe(t *testing.T) {
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("123", types.DefaultUserServer),
				IsFromMe: true,
			},
			ID:        "MSG123",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			Conversation: protoString("hello"),
		},
	}

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeMessage {
		t.Fatalf("expected event type %s, got %s", EventTypeMessage, eventType)
	}
	if value, ok := payload["IsFromMe"]; !ok {
		t.Fatalf("expected IsFromMe in payload")
	} else if isFromMe, ok := value.(bool); !ok || !isFromMe {
		t.Fatalf("expected IsFromMe=true, got %v", value)
	}
}

func TestBuildEventPayloadRevokedIncludesIsFromMe(t *testing.T) {
	key := &waCommon.MessageKey{
		RemoteJID: protoString("123@s.whatsapp.net"),
		FromMe:    protoBool(true),
		ID:        protoString("REV123"),
	}
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("123", types.DefaultUserServer),
				IsFromMe: true,
			},
			ID:        "MSG124",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			ProtocolMessage: &waE2E.ProtocolMessage{
				Type: protoProtocolMessageType(waE2E.ProtocolMessage_REVOKE),
				Key:  key,
			},
		},
	}

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeMessageRevoked {
		t.Fatalf("expected event type %s, got %s", EventTypeMessageRevoked, eventType)
	}
	// O apagado tinha tipo próprio a caminho: o payload saía com "Unknown"
	// porque o protocolo não tem campo de conteúdo, e o aplicativo tratava
	// isso como aviso sem tipo. Agora o Type identifica o apagado.
	if got := payload["Type"]; got != MessageTypeRevoked {
		t.Fatalf("expected Type %q in revoked payload, got %v", MessageTypeRevoked, got)
	}
	if value, ok := payload["IsFromMe"]; !ok {
		t.Fatalf("expected IsFromMe in payload")
	} else if isFromMe, ok := value.(bool); !ok || !isFromMe {
		t.Fatalf("expected IsFromMe=true, got %v", value)
	}
}

func TestBuildEventPayloadReactionIncludesTargetMessageID(t *testing.T) {
	evt := reactionEventForTest("reaction-event-1", "MSG100", "\U0001f44d")

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeMessageReaction {
		t.Fatalf("expected event type %s, got %s", EventTypeMessageReaction, eventType)
	}
	if got := payload["Reaction"]; got != "\U0001f44d" {
		t.Fatalf("expected Reaction payload, got %v", got)
	}
	if got := payload["ReactedMessageID"]; got != "MSG100" {
		t.Fatalf("expected ReactedMessageID MSG100, got %v", got)
	}
}

func TestBuildEventPayloadStatusResponseWithAudio(t *testing.T) {
	config.WhatsappAutoDownloadMedia = false
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("123", types.DefaultUserServer),
				IsFromMe: false,
			},
			ID:        "MSG_STATUS_REPLY",
			Timestamp: time.Now(),
		},
		Message: &waE2E.Message{
			AudioMessage: &waE2E.AudioMessage{
				URL:      protoString("https://example.com/audio.ogg"),
				Mimetype: protoString("audio/ogg"),
				ContextInfo: &waE2E.ContextInfo{
					RemoteJID:     protoString("status@broadcast"),
					StanzaID:      protoString("STATUS_MSG_ID"),
					Participant:   protoString("456@s.whatsapp.net"),
					QuotedMessage: &waE2E.Message{Conversation: protoString("status text")},
				},
			},
		},
	}

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeStatusResponseMessage {
		t.Fatalf("expected event type %s, got %s", EventTypeStatusResponseMessage, eventType)
	}
	if payload["Type"] != "StatusResponseMessage" {
		t.Fatalf("expected Type=StatusResponseMessage, got %v", payload["Type"])
	}
	if payload["QuotedStatusID"] != "STATUS_MSG_ID" {
		t.Fatalf("expected QuotedStatusID=STATUS_MSG_ID, got %v", payload["QuotedStatusID"])
	}
	if payload["QuotedStatusSender"] != "456@s.whatsapp.net" {
		t.Fatalf("expected QuotedStatusSender=456@s.whatsapp.net, got %v", payload["QuotedStatusSender"])
	}
	if payload["QuotedStatusText"] != "status text" {
		t.Fatalf("expected QuotedStatusText='status text', got %v", payload["QuotedStatusText"])
	}

	// Check if audio info is still there
	if payload["Audio"] == nil {
		t.Fatal("expected Audio payload to be present")
	}
}

func TestBuildEventPayloadReactionWithoutKeyDoesNotPanic(t *testing.T) {
	evt := reactionEventForTest("reaction-event-2", "MSG101", "\U0001f44d")
	evt.Message.ReactionMessage.Key = nil

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeMessageReaction {
		t.Fatalf("expected event type %s, got %s", EventTypeMessageReaction, eventType)
	}
	if _, ok := payload["ReactedMessageID"]; ok {
		t.Fatalf("expected no ReactedMessageID when reaction key is missing")
	}
}

func protoString(value string) *string {
	return &value
}

func protoBool(value bool) *bool {
	return &value
}

func protoProtocolMessageType(value waE2E.ProtocolMessage_Type) *waE2E.ProtocolMessage_Type {
	return &value
}

func TestBuildEventPayloadImageWithCaption(t *testing.T) {
	config.WhatsappAutoDownloadMedia = false
	caption := "Check this out!"
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("456", types.DefaultUserServer),
				IsFromMe: false,
			},
			ID:        "MSG200",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			ImageMessage: &waE2E.ImageMessage{
				Caption: &caption,
			},
		},
	}

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeMessage {
		t.Fatalf("expected event type %s, got %s", EventTypeMessage, eventType)
	}
	body, ok := payload["Body"]
	if !ok {
		t.Fatal("expected Body in payload for image with caption")
	}
	if body != "Check this out!" {
		t.Fatalf("expected Body='Check this out!', got %v", body)
	}
    if payload["Message"] != "Check this out!" {
		t.Fatalf("expected Message='Check this out!', got %v", payload["Message"])
	}
}

func TestBuildEventPayloadVideoWithCaption(t *testing.T) {
	config.WhatsappAutoDownloadMedia = false
	caption := "Watch this video"
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("456", types.DefaultUserServer),
				IsFromMe: false,
			},
			ID:        "MSG201",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			VideoMessage: &waE2E.VideoMessage{
				Caption: &caption,
			},
		},
	}

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeMessage {
		t.Fatalf("expected event type %s, got %s", EventTypeMessage, eventType)
	}
	body, ok := payload["Body"]
	if !ok {
		t.Fatal("expected Body in payload for video with caption")
	}
	if body != "Watch this video" {
		t.Fatalf("expected Body='Watch this video', got %v", body)
	}
    if payload["Message"] != "Watch this video" {
		t.Fatalf("expected Message='Watch this video', got %v", payload["Message"])
	}
}

func TestBuildEventPayloadImageWithoutCaption(t *testing.T) {
	config.WhatsappAutoDownloadMedia = false
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("456", types.DefaultUserServer),
				IsFromMe: false,
			},
			ID:        "MSG202",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			ImageMessage: &waE2E.ImageMessage{},
		},
	}

	_, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if _, ok := payload["Body"]; ok {
		t.Fatal("expected no Body in payload for image without caption")
	}
}

func TestBuildEventPayloadDocumentWithCaption(t *testing.T) {
	config.WhatsappAutoDownloadMedia = false
	caption := "Important document"
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("456", types.DefaultUserServer),
				IsFromMe: false,
			},
			ID:        "MSG203",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			DocumentMessage: &waE2E.DocumentMessage{
				Caption: &caption,
			},
		},
	}

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if eventType != EventTypeMessage {
		t.Fatalf("expected event type %s, got %s", EventTypeMessage, eventType)
	}
	body, ok := payload["Body"]
	if !ok {
		t.Fatal("expected Body in payload for document with caption")
	}
	if body != "Important document" {
		t.Fatalf("expected Body='Important document', got %v", body)
	}
    if payload["Message"] != "Important document" {
		t.Fatalf("expected Message='Important document', got %v", payload["Message"])
	}
}

func TestBuildEventPayloadQuotedBodyUsesQuotedCaption(t *testing.T) {
	oldAutoDownload := config.WhatsappAutoDownloadMedia
	config.WhatsappAutoDownloadMedia = false
	t.Cleanup(func() {
		config.WhatsappAutoDownloadMedia = oldAutoDownload
	})

	tests := []struct {
		name           string
		quotedMessage  func(*string) *waE2E.Message
		wantQuotedBody string
	}{
		{
			name: "uses quoted image caption",
			quotedMessage: func(caption *string) *waE2E.Message {
				return &waE2E.Message{
					ImageMessage: &waE2E.ImageMessage{
						Caption: caption,
					},
				}
			},
			wantQuotedBody: "Launch checklist",
		},
		{
			name: "uses quoted document caption",
			quotedMessage: func(caption *string) *waE2E.Message {
				return &waE2E.Message{
					DocumentMessage: &waE2E.DocumentMessage{
						Caption: caption,
					},
				}
			},
			wantQuotedBody: "Project brief",
		},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			replyText := "Thanks for the update"
			quotedCaption := tt.wantQuotedBody
			evt := &events.Message{
				Info: types.MessageInfo{
					MessageSource: types.MessageSource{
						Chat:     types.NewJID("123", types.DefaultUserServer),
						Sender:   types.NewJID("456", types.DefaultUserServer),
						IsFromMe: false,
					},
					ID:        "MSG206",
					Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
				},
				Message: &waE2E.Message{
					ExtendedTextMessage: &waE2E.ExtendedTextMessage{
						Text: &replyText,
						ContextInfo: &waE2E.ContextInfo{
							StanzaID:      protoString("QUOTE206"),
							QuotedMessage: tt.quotedMessage(&quotedCaption),
						},
					},
				},
			}

			eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
			assert.NoError(t, err)
			assert.Equal(t, EventTypeMessage, eventType)
            assert.Equal(t, "QuoteMessage", payload["Type"])
			assert.Contains(t, payload, "QuotedBody")
			assert.Equal(t, tt.wantQuotedBody, payload["QuotedBody"])
            assert.Equal(t, replyText, payload["Message"])
		})
	}
}

func TestBuildEventPayloadContactIncludesPhoneNumber(t *testing.T) {
	name := "Alice"
	vcard := "BEGIN:VCARD\nVERSION:3.0\nN:;Alice;;;\nFN:Alice\nTEL;type=Mobile:+62 812 3456 7890\nEND:VCARD"
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("456", types.DefaultUserServer),
				IsFromMe: false,
			},
			ID:        "MSG204",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			ContactMessage: &waE2E.ContactMessage{
				DisplayName: &name,
				Vcard:       &vcard,
			},
		},
	}

	_, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}

	contact, ok := payload["Contact"].(webhookContactPayload)
	if !ok {
		t.Fatalf("expected Contact payload to be webhookContactPayload, got %T", payload["Contact"])
	}
	if contact.DisplayName != "Alice" {
		t.Fatalf("expected display name Alice, got %q", contact.DisplayName)
	}
	if contact.PhoneNumber != "+62 812 3456 7890" {
		t.Fatalf("expected phone number from vCard, got %q", contact.PhoneNumber)
	}
}

func TestBuildEventPayloadContactsArrayIncludesPhoneNumbers(t *testing.T) {
	nameOne := "Alice"
	vcardOne := "BEGIN:VCARD\nVERSION:3.0\nN:;Alice;;;\nFN:Alice\nTEL;type=Mobile:+62 812 3456 7890\nEND:VCARD"
	nameTwo := "Bob"
	vcardTwo := "BEGIN:VCARD\nVERSION:3.0\nN:;Bob;;;\nFN:Bob\nTEL;type=Mobile:+62 813 9876 5432\nEND:VCARD"
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("456", types.DefaultUserServer),
				IsFromMe: false,
			},
			ID:        "MSG205",
			Timestamp: time.Date(2026, time.February, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			ContactsArrayMessage: &waE2E.ContactsArrayMessage{
				Contacts: []*waE2E.ContactMessage{
					{
						DisplayName: &nameOne,
						Vcard:       &vcardOne,
					},
					{
						DisplayName: &nameTwo,
						Vcard:       &vcardTwo,
					},
				},
			},
		},
	}

	_, payload, err := buildEventPayload(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}

	contacts, ok := payload["ContactsArray"].([]webhookContactPayload)
	if !ok {
		t.Fatalf("expected ContactsArray to be []webhookContactPayload, got %T", payload["ContactsArray"])
	}
	if len(contacts) != 2 {
		t.Fatalf("expected 2 contacts, got %d", len(contacts))
	}
	if contacts[0].PhoneNumber != "+62 812 3456 7890" {
		t.Fatalf("expected first phone number, got %q", contacts[0].PhoneNumber)
	}
	if contacts[1].PhoneNumber != "+62 813 9876 5432" {
		t.Fatalf("expected second phone number, got %q", contacts[1].PhoneNumber)
	}
}

// TestBuildEventPayloadDiscardsUnknown: mensagem sem tipo reconhecido não vira
// webhook. Antes ela saía com "Type": "Unknown" e o aplicativo tinha de
// adivinhar (recibo, presença, sincronização de grupo chegavam assim); agora a
// própria API descarta, com um erro que o envio trata como "nada a enviar".
func TestBuildEventPayloadDiscardsUnknown(t *testing.T) {
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:     types.NewJID("123", types.DefaultUserServer),
				Sender:   types.NewJID("123", types.DefaultUserServer),
				IsFromMe: true,
			},
			ID:        "EMPTY1",
			Timestamp: time.Date(2026, time.December, 8, 10, 0, 0, 0, time.UTC),
		},
		// Só o MessageContextInfo preenchido: nada de conteúdo reconhecível.
		Message: &waE2E.Message{},
	}

	eventType, payload, err := buildEventPayload(context.Background(), nil, evt)
	if !errors.Is(err, errEventoDescartado) {
		t.Fatalf("expected errEventoDescartado, got %v (type %q)", err, eventType)
	}
	if payload != nil {
		t.Fatalf("expected no payload for discarded message, got %v", payload)
	}

	// O caminho completo (createWebhookEvent) não devolve evento nenhum.
	if webhookEvent, err := createWebhookEvent(context.Background(), nil, evt); !errors.Is(err, errEventoDescartado) || webhookEvent != nil {
		t.Fatalf("expected createWebhookEvent to discard, got %v / %v", webhookEvent, err)
	}
}

// TestRevokedNeverReportsUnknown: o apagado continua saindo, agora com tipo
// próprio (MessageTypeRevoked) e nunca com "Unknown".
func TestRevokedNeverReportsUnknown(t *testing.T) {
	key := &waCommon.MessageKey{
		RemoteJID: protoString("123@s.whatsapp.net"),
		FromMe:    protoBool(true),
		ID:        protoString("REV456"),
	}
	evt := &events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat:   types.NewJID("123", types.DefaultUserServer),
				Sender: types.NewJID("123", types.DefaultUserServer),
			},
			ID:        "PROTO1",
			Timestamp: time.Date(2026, time.December, 8, 10, 0, 0, 0, time.UTC),
		},
		Message: &waE2E.Message{
			ProtocolMessage: &waE2E.ProtocolMessage{
				Type: protoProtocolMessageType(waE2E.ProtocolMessage_REVOKE),
				Key:  key,
			},
		},
	}

	webhookEvent, err := createWebhookEvent(context.Background(), nil, evt)
	if err != nil {
		t.Fatalf("expected no error, got %v", err)
	}
	if webhookEvent.Event != EventTypeMessageRevoked {
		t.Fatalf("expected event %s, got %s", EventTypeMessageRevoked, webhookEvent.Event)
	}
	if got := webhookEvent.Payload["Type"]; got != MessageTypeRevoked {
		t.Fatalf("expected Type %q, got %v", MessageTypeRevoked, got)
	}
	if got := webhookEvent.Payload["RevokedMessageID"]; got != "REV456" {
		t.Fatalf("expected RevokedMessageID REV456, got %v", got)
	}
}
