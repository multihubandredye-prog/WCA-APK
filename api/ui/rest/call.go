package rest

import (
	domainCall "github.com/multihubandredye-prog/WCA-APK/api/domains/call"
	"github.com/multihubandredye-prog/WCA-APK/api/infrastructure/whatsapp"
	"github.com/multihubandredye-prog/WCA-APK/api/pkg/utils"
	"github.com/gofiber/fiber/v2"
)

type Call struct {
	Service domainCall.ICallUsecase
}

// InitRestCall registers the routes that act on a call started by the peer.
//
// POST /call/reject mirrors upstream (src/ui/rest/call.go): body
// {caller_jid, call_id}, both required. The fork also accepts "phone" in place
// of "caller_jid", because every other route of this API uses that name and the
// WCA app builds its bodies from it.
func InitRestCall(app fiber.Router, service domainCall.ICallUsecase) Call {
	rest := Call{Service: service}
	app.Post("/call/reject", rest.RejectCall)
	return rest
}

func (controller *Call) RejectCall(c *fiber.Ctx) error {
	var request domainCall.RejectCallRequest
	err := c.BodyParser(&request)
	utils.PanicIfNeeded(err)

	// No SanitizePhone here on purpose: the caller of this route sends the JID the
	// event gave (with @s.whatsapp.net, @lid or @g.us), and SanitizePhone appends a
	// server only to values without "@". utils.ParseJID already covers a bare
	// number. Upstream does the same (src/ui/rest/call.go).
	err = controller.Service.RejectCall(
		whatsapp.ContextWithDevice(c.UserContext(), getDeviceFromCtx(c)),
		request.JID(),
		request.CallID,
	)
	utils.PanicIfNeeded(err)

	return c.JSON(utils.ResponseData{
		Status:  200,
		Code:    "SUCCESS",
		Message: "Call rejected successfully",
		Results: nil,
	})
}
