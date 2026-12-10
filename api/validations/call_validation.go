package validations

import (
	"regexp"
	"strings"

	pkgError "github.com/multihubandredye-prog/WCA-APK/api/pkg/error"
)

// callIDPattern matches the identifier WhatsApp puts on a call offer. It is the
// same shape the WCA app accepts as an event id (InterpretadorEvento.java), so a
// call id that reaches the app can always come back to this route.
var callIDPattern = regexp.MustCompile(`^[0-9A-Za-z._-]{1,200}$`)

// ValidateRejectCall checks the two identifiers needed to hang up an incoming
// call: who is calling, and which of their calls to drop.
//
// The call id is mandatory on purpose. Rejecting "the current call of this
// number" would need a table of live calls that does not survive an API restart,
// and a wrong id silently hangs up the wrong person.
func ValidateRejectCall(callerJID string, callID string) error {
	if strings.TrimSpace(callerJID) == "" {
		return pkgError.ValidationError("caller_jid cannot be empty")
	}
	callID = strings.TrimSpace(callID)
	if callID == "" {
		return pkgError.ValidationError("call_id cannot be empty")
	}
	if !callIDPattern.MatchString(callID) {
		return pkgError.ValidationError("call_id format is invalid")
	}
	return nil
}
