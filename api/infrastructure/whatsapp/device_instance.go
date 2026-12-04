package whatsapp

import (
	"sync"
	"time"

	domainChatStorage "github.com/multihubandredye-prog/WCA-APK/api/domains/chatstorage"
	domainDevice "github.com/multihubandredye-prog/WCA-APK/api/domains/device"
	"github.com/purpshell/meowcaller"
	"go.mau.fi/whatsmeow"
)

// DeviceInstance bundles a WhatsApp client with device metadata and scoped storage.
type DeviceInstance struct {
	mu              sync.RWMutex
	id              string
	client          *whatsmeow.Client
	chatStorageRepo domainChatStorage.IChatStorageRepository
	state           domainDevice.DeviceState
	displayName     string
	phoneNumber     string
	jid             string
	createdAt       time.Time
	onLoggedOut     func(deviceID string) // Callback for remote logout cleanup

	// caller is the meowcaller VoIP client bound to this device's whatsmeow
	// client. It MUST be created before the whatsmeow client connects (see
	// NewMeowCaller); it is what makes outbound calls leave "Conectando...".
	caller   *meowcaller.Client
	incoming *incomingRegistry
}

func NewDeviceInstance(deviceID string, client *whatsmeow.Client, chatStorageRepo domainChatStorage.IChatStorageRepository) *DeviceInstance {
	jid := ""
	display := ""
	if client != nil && client.Store != nil && client.Store.ID != nil {
		jid = client.Store.ID.ToNonAD().String()
		display = client.Store.PushName
	}

	d := &DeviceInstance{
		id:              deviceID,
		client:          client,
		chatStorageRepo: chatStorageRepo,
		state:           domainDevice.DeviceStateDisconnected,
		displayName:     display,
		jid:             jid,
		createdAt:       time.Now(),
		caller:          NewMeowCaller(client),
		incoming:        newIncomingRegistry(),
	}
	if d.caller != nil {
		d.caller.OnIncomingCall(func(call *meowcaller.Call) { d.incoming.register(call) })
	}
	return d
}

func (d *DeviceInstance) ID() string {
	return d.id
}

func (d *DeviceInstance) GetClient() *whatsmeow.Client {
	d.mu.RLock()
	defer d.mu.RUnlock()
	return d.client
}

// GetCaller returns the meowcaller VoIP client bound to this device's
// whatsmeow client, or nil when there is none (no client / legacy instance).
func (d *DeviceInstance) GetCaller() *meowcaller.Client {
	d.mu.RLock()
	defer d.mu.RUnlock()
	return d.caller
}

func (d *DeviceInstance) GetChatStorage() domainChatStorage.IChatStorageRepository {
	d.mu.RLock()
	defer d.mu.RUnlock()
	return d.chatStorageRepo
}

func (d *DeviceInstance) SetState(state domainDevice.DeviceState) {
	d.mu.Lock()
	d.state = state
	d.mu.Unlock()
}

func (d *DeviceInstance) State() domainDevice.DeviceState {
	d.mu.RLock()
	defer d.mu.RUnlock()
	return d.state
}

func (d *DeviceInstance) DisplayName() string {
	d.mu.RLock()
	defer d.mu.RUnlock()
	return d.displayName
}

func (d *DeviceInstance) PhoneNumber() string {
	d.mu.RLock()
	defer d.mu.RUnlock()
	return d.phoneNumber
}

func (d *DeviceInstance) JID() string {
	d.mu.RLock()
	defer d.mu.RUnlock()
	return d.jid
}

func (d *DeviceInstance) CreatedAt() time.Time {
	return d.createdAt
}

// SetClient attaches a WhatsApp client to this instance and updates metadata.
func (d *DeviceInstance) SetClient(client *whatsmeow.Client) {
	d.mu.Lock()
	defer d.mu.Unlock()
	if d.client == client && d.caller != nil {
		return
	}
	if d.incoming != nil {
		d.incoming.clear()
	}
	d.client = client
	// Rebind the VoIP caller to the new client while it is still
	// disconnected, so the call interception is in place before connecting.
	d.caller = NewMeowCaller(client)
	if d.caller != nil {
		d.caller.OnIncomingCall(func(call *meowcaller.Call) { d.incoming.register(call) })
	}
	d.refreshIdentityLocked()
	d.state = domainDevice.DeviceStateDisconnected
}

// adoptClient shares the already-installed call engine and inbound registry when a
// legacy instance is replaced by its registry instance. Creating another engine
// on the same whatsmeow client would decrypt each incoming offer twice, and the
// old event handler would continue recording offers on a different registry.
func (d *DeviceInstance) adoptClient(source *DeviceInstance) {
	if source == nil || source == d {
		return
	}
	source.mu.RLock()
	client, caller, incoming := source.client, source.caller, source.incoming
	source.mu.RUnlock()
	d.mu.Lock()
	defer d.mu.Unlock()
	if d.incoming != nil && d.incoming != incoming {
		d.incoming.clear()
	}
	d.client, d.caller, d.incoming = client, caller, incoming
	if d.incoming == nil {
		d.incoming = newIncomingRegistry()
	}
	d.refreshIdentityLocked()
	d.state = domainDevice.DeviceStateDisconnected
}

// SetChatStorage swaps the chat storage repository for this device.
func (d *DeviceInstance) SetChatStorage(repo domainChatStorage.IChatStorageRepository) {
	d.mu.Lock()
	defer d.mu.Unlock()
	d.chatStorageRepo = repo
}

// IsConnected returns the live connection flag if a client exists.
func (d *DeviceInstance) IsConnected() bool {
	d.mu.RLock()
	client := d.client
	d.mu.RUnlock()
	if client == nil {
		return false
	}
	return client.IsConnected()
}

// IsLoggedIn returns the login status if a client exists.
func (d *DeviceInstance) IsLoggedIn() bool {
	d.mu.RLock()
	client := d.client
	d.mu.RUnlock()
	if client == nil {
		return false
	}
	return client.IsLoggedIn()
}

// UpdateStateFromClient refreshes the snapshot state based on the client flags.
func (d *DeviceInstance) UpdateStateFromClient() domainDevice.DeviceState {
	d.mu.Lock()
	defer d.mu.Unlock()

	switch {
	case d.client != nil && d.client.IsLoggedIn():
		d.state = domainDevice.DeviceStateLoggedIn
	case d.client != nil && d.client.IsConnected():
		d.state = domainDevice.DeviceStateConnected
	default:
		d.state = domainDevice.DeviceStateDisconnected
	}

	d.refreshIdentityLocked()
	return d.state
}

func (d *DeviceInstance) refreshIdentityLocked() {
	if d.client != nil && d.client.Store != nil && d.client.Store.ID != nil {
		d.jid = d.client.Store.ID.ToNonAD().String()
		d.displayName = d.client.Store.PushName
	}
}

func (d *DeviceInstance) SetOnLoggedOut(callback func(deviceID string)) {
	d.mu.Lock()
	defer d.mu.Unlock()
	d.onLoggedOut = callback
}

func (d *DeviceInstance) TriggerLoggedOut() {
	d.mu.RLock()
	callback := d.onLoggedOut
	deviceID := d.id
	d.mu.RUnlock()

	if callback != nil {
		callback(deviceID)
	}
}
