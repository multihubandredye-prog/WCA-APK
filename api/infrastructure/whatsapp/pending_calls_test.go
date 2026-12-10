package whatsapp

import (
	"strconv"
	"testing"
	"time"

	"go.mau.fi/whatsmeow/types"
)

func TestRememberCallOfferKeepsTheRawJID(t *testing.T) {
	defer ForgetCallOffer("C1")
	RememberCallOffer("C1", types.NewJID("5581912345678", "s.whatsapp.net"), types.EmptyJID)
	got, ok := CallOfferTarget("C1")
	if !ok {
		t.Fatal("offer was not remembered")
	}
	if got.String() != "5581912345678@s.whatsapp.net" {
		t.Fatalf("got %s, want the caller JID", got.String())
	}
}

// A group offer must be answered on the group JID: the call belongs to the group,
// and rejecting the personal JID does nothing.
func TestRememberCallOfferPrefersTheGroup(t *testing.T) {
	defer ForgetCallOffer("G1")
	caller := types.NewJID("5581912345678", "s.whatsapp.net")
	group := types.NewJID("123456789012345678-1234567890", "g.us")
	RememberCallOffer("G1", caller, group)
	got, ok := CallOfferTarget("G1")
	if !ok {
		t.Fatal("group offer was not remembered")
	}
	if got != group {
		t.Fatalf("got %s, want the group JID %s", got.String(), group.String())
	}
}

func TestCallOfferTargetDesconhecido(t *testing.T) {
	if _, ok := CallOfferTarget("NAO-EXISTE"); ok {
		t.Fatal("unknown call id must not resolve to a target")
	}
}

// An expired row must not be usable: it could hang up a different call that
// happens to reuse the identifier.
func TestRememberCallOfferExpira(t *testing.T) {
	RememberCallOffer("OLD", types.NewJID("5581900000000", "s.whatsapp.net"), types.EmptyJID)
	pendingCallsMu.Lock()
	row := pendingCalls["OLD"]
	row.stamped = time.Now().Add(-pendingCallTTL - time.Minute)
	pendingCalls["OLD"] = row
	pendingCallsMu.Unlock()
	defer ForgetCallOffer("OLD")
	if _, ok := CallOfferTarget("OLD"); ok {
		t.Fatal("an offer older than the TTL must not resolve")
	}
}

// The table is bounded: a device that rings all day without rejecting anything
// must not grow it forever.
func TestPendingCallsSaoLimitadas(t *testing.T) {
	for i := 0; i < pendingCallLimit+40; i++ {
		RememberCallOffer(string(rune('a'+i%26))+string(rune('a'+i%17))+strconv.Itoa(i),
			types.NewJID("5581900000000", "s.whatsapp.net"), types.EmptyJID)
	}
	pendingCallsMu.Lock()
	total := len(pendingCalls)
	pendingCallsMu.Unlock()
	if total > pendingCallLimit {
		t.Fatalf("table has %d rows, the limit is %d", total, pendingCallLimit)
	}
	for i := 0; i < pendingCallLimit+40; i++ {
		ForgetCallOffer(string(rune('a'+i%26)) + string(rune('a'+i%17)) + strconv.Itoa(i))
	}
}
