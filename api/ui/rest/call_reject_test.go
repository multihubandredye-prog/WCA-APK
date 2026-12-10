package rest

import (
	"context"
	"net/http/httptest"
	"strings"
	"testing"

	domainCall "github.com/multihubandredye-prog/WCA-APK/api/domains/call"
	"github.com/gofiber/fiber/v2"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// fakeCallService captures the RejectCall arguments without touching WhatsApp.
// The embedded nil interface panics on any other method, which is fine: these
// tests only exercise POST /call/reject.
type fakeCallService struct {
	domainCall.ICallUsecase
	jid    string
	id     string
	errOut error
}

func (f *fakeCallService) RejectCall(ctx context.Context, callerJID string, callID string) error {
	f.jid, f.id = callerJID, callID
	return f.errOut
}

func TestRejectCallRouteIsRegistered(t *testing.T) {
	app := fiber.New()
	InitRestCall(app, &fakeCallService{})
	var found bool
	for _, route := range app.GetRoutes() {
		if route.Method == fiber.MethodPost && route.Path == "/call/reject" {
			found = true
		}
	}
	require.True(t, found, "POST /call/reject must be registered (the WCA app hangs up calls through it)")
}

func TestRejectCallForwardsBothIdentifiers(t *testing.T) {
	svc := &fakeCallService{}
	app := fiber.New()
	InitRestCall(app, svc)

	req := httptest.NewRequest("POST", "/call/reject",
		strings.NewReader(`{"caller_jid":"5581912345678@s.whatsapp.net","call_id":"ABC123"}`))
	req.Header.Set("Content-Type", "application/json")

	resp, err := app.Test(req)
	require.NoError(t, err)
	assert.Equal(t, 200, resp.StatusCode)
	assert.Equal(t, "5581912345678@s.whatsapp.net", svc.jid)
	assert.Equal(t, "ABC123", svc.id)
}

// The fork accepts "phone" because every other route of this API names the
// target that way, and the app builds its request bodies from "phone".
func TestRejectCallAcceptsPhoneAlias(t *testing.T) {
	svc := &fakeCallService{}
	app := fiber.New()
	InitRestCall(app, svc)

	req := httptest.NewRequest("POST", "/call/reject",
		strings.NewReader(`{"phone":"5581998765432@s.whatsapp.net","call_id":"XYZ789"}`))
	req.Header.Set("Content-Type", "application/json")

	resp, err := app.Test(req)
	require.NoError(t, err)
	assert.Equal(t, 200, resp.StatusCode)
	assert.Equal(t, "5581998765432@s.whatsapp.net", svc.jid)
	assert.Equal(t, "XYZ789", svc.id)
}

func TestRejectCallPrefersCallerJIDWhenBothAreSent(t *testing.T) {
	svc := &fakeCallService{}
	app := fiber.New()
	InitRestCall(app, svc)

	req := httptest.NewRequest("POST", "/call/reject",
		strings.NewReader(`{"caller_jid":"5581912345678@lid","phone":"5581999999999@s.whatsapp.net","call_id":"L1"}`))
	req.Header.Set("Content-Type", "application/json")

	_, err := app.Test(req)
	require.NoError(t, err)
	assert.Equal(t, "5581912345678@lid", svc.jid, "the upstream name must win, so an LID is never replaced by a normalized number")
}
