package usecase

import (
	"context"
	"fmt"
	"strings"
	"time"

	domainCall "github.com/multihubandredye-prog/WCA-APK/api/domains/call"
	"github.com/multihubandredye-prog/WCA-APK/api/infrastructure/whatsapp"
	pkgError "github.com/multihubandredye-prog/WCA-APK/api/pkg/error"
	"github.com/multihubandredye-prog/WCA-APK/api/pkg/utils"
	"github.com/multihubandredye-prog/WCA-APK/api/validations"
	"github.com/sirupsen/logrus"
)

type serviceCall struct{}

// NewCallService builds the usecase for calls the peer started. It needs no
// repository: the identifiers come from the offer the API itself received.
func NewCallService() domainCall.ICallUsecase {
	return &serviceCall{}
}

// RejectCall hangs up an incoming call that is still ringing.
//
// Same logic as upstream github.com/aldinokemal/go-whatsapp-web-multidevice
// (src/usecase/call.go): validate, take the client of the device in context,
// then client.RejectCall. One fork-specific step is added, described below.
func (service serviceCall) RejectCall(ctx context.Context, callerJID string, callID string) error {
	callID = strings.TrimSpace(callID)
	if err := validations.ValidateRejectCall(callerJID, callID); err != nil {
		return err
	}

	client := whatsapp.ClientFromContext(ctx)
	if client == nil {
		return pkgError.ErrWaCLI
	}
	utils.MustLogin(client)

	// Which JID to address: the one the offer actually arrived on wins over the
	// number the caller was told about. The webhook normalizes @lid to
	// @s.whatsapp.net, and a group offer belongs to the group JID, so answering
	// with the normalized number can be refused by the protocol. The raw pair is
	// kept in memory by handleCallOffer; when the offer is unknown (API restarted,
	// call id from another device) the request value is used, like upstream.
	target, remembered := whatsapp.CallOfferTarget(callID)
	if !remembered {
		parsed, err := utils.ParseJID(callerJID)
		if err != nil {
			return err
		}
		target = parsed
	}

	rejectCtx, cancel := context.WithTimeout(ctx, 10*time.Second)
	defer cancel()

	if err := client.RejectCall(rejectCtx, target, callID); err != nil {
		logrus.WithError(err).Errorf("Failed to reject call %s from %s", callID, target.String())
		return fmt.Errorf("failed to reject call: %w", err)
	}

	logrus.Infof("Rejected call %s from %s (offer remembered: %v)", callID, target.String(), remembered)
	whatsapp.ForgetCallOffer(callID)
	return nil
}
