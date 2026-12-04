package whatsapp

import (
	"errors"
	"os"
	"path/filepath"
	"strings"
)

// The legacy Tasker location remains unchanged unless the host explicitly
// provides its own private directory. Invalid overrides fail closed.
func autoCallDirectory() (string, error) {
	value, provided := os.LookupEnv("WCA_AUTO_CALL_DIR")
	if !provided {
		return AutoCallAudioDir, nil
	}
	if value == "" || strings.TrimSpace(value) != value || !filepath.IsAbs(value) {
		return "", errors.New("invalid private automatic call directory")
	}
	clean := filepath.Clean(value)
	if clean == string(filepath.Separator) {
		return "", errors.New("invalid private automatic call directory")
	}
	return clean, nil
}

func autoCallPoliciesPath() (string, error) {
	dir, err := autoCallDirectory()
	if err != nil {
		return "", err
	}
	return filepath.Join(dir, "auto-call-policies.json"), nil
}
