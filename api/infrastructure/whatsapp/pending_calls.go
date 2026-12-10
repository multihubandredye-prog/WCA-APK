package whatsapp

import (
	"sync"
	"time"

	"go.mau.fi/whatsmeow/types"
)

// pendingCallTTL is how long an incoming offer stays addressable by
// POST /call/reject. WhatsApp rings for well under a minute, so the window only
// has to outlive the trip offer -> webhook -> app -> task -> HTTP, with room
// for a slow device.
const pendingCallTTL = 5 * time.Minute

// pendingCallLimit bounds the table: a device that never rejects anything must
// not grow memory without limit.
const pendingCallLimit = 128

type pendingCall struct {
	target  types.JID // what the protocol addressed the offer to: the caller, or the group in a group call
	caller  types.JID // who called
	stamped time.Time
}

var (
	pendingCallsMu sync.Mutex
	pendingCalls   = make(map[string]pendingCall)
)

// RememberCallOffer stores the raw identifiers of an incoming call.
//
// Why this exists: the webhook payload normalizes the caller (@lid is turned
// into @s.whatsapp.net by NormalizeJIDFromLID in createCallOfferPayload), but
// whatsmeow must be addressed with the JID the offer actually arrived on --
// that is why the auto-reject branch uses evt.CallCreator and not the payload
// value. The app only ever sees the normalized number, so the API has to keep
// the raw one if a task is going to hang up later.
func RememberCallOffer(callID string, caller, groupJID types.JID) {
	if callID == "" {
		return
	}
	target := caller
	if !groupJID.IsEmpty() {
		target = groupJID // group call: the offer belongs to the group
	}
	now := time.Now()
	pendingCallsMu.Lock()
	defer pendingCallsMu.Unlock()
	pendingCalls[callID] = pendingCall{target: target, caller: caller, stamped: now}
	// Evict expired rows first; only then enforce the cap, so a burst of live
	// calls does not throw away a call that could still be rejected.
	for id, row := range pendingCalls {
		if now.Sub(row.stamped) > pendingCallTTL {
			delete(pendingCalls, id)
		}
	}
	for len(pendingCalls) > pendingCallLimit {
		oldestID, oldest := "", time.Time{}
		for id, row := range pendingCalls {
			if oldestID == "" || row.stamped.Before(oldest) {
				oldestID, oldest = id, row.stamped
			}
		}
		if oldestID == "" {
			return
		}
		delete(pendingCalls, oldestID)
	}
}

// CallOfferTarget returns the JID an incoming call must be addressed to, when
// the offer is still known. The second result is false for unknown or expired
// call ids.
func CallOfferTarget(callID string) (types.JID, bool) {
	pendingCallsMu.Lock()
	defer pendingCallsMu.Unlock()
	row, ok := pendingCalls[callID]
	if !ok || time.Since(row.stamped) > pendingCallTTL {
		return types.JID{}, false
	}
	return row.target, true
}

// ForgetCallOffer drops a remembered call, used when the call ends.
func ForgetCallOffer(callID string) {
	pendingCallsMu.Lock()
	defer pendingCallsMu.Unlock()
	delete(pendingCalls, callID)
}
