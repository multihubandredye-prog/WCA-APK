package call

import "context"

// ICallUsecase is the contract for call operations that act on a call the
// peer started. Outgoing calls (with audio) live in domains/send, because they
// are an action of the "send" family and the app already groups them there.
type ICallUsecase interface {
	// RejectCall hangs up an incoming call that is still ringing.
	RejectCall(ctx context.Context, callerJID string, callID string) error
}

// RejectCallRequest is the payload of POST /call/reject.
//
// CallerJID keeps the upstream name (github.com/aldinokemal/go-whatsapp-web-multidevice)
// so a call reject built against upstream works here unchanged. Phone is the
// name this fork uses in every other route (POST /send/call, /send/message...),
// and the WCA app sends it, so either field is accepted.
type RejectCallRequest struct {
	CallerJID string `json:"caller_jid" form:"caller_jid"`
	Phone     string `json:"phone" form:"phone"`
	CallID    string `json:"call_id" form:"call_id"`
}

// JID returns whichever sender identifier was provided, preferring the
// upstream name when both are present.
func (r RejectCallRequest) JID() string {
	if r.CallerJID != "" {
		return r.CallerJID
	}
	return r.Phone
}
