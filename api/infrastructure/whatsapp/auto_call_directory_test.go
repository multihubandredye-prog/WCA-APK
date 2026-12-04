package whatsapp

import (
	"os"
	"path/filepath"
	"testing"
)

func TestAutoCallPrivateDirectory(t *testing.T) {
	t.Run("legacy-default", func(t *testing.T) {
		old, had := os.LookupEnv("WCA_AUTO_CALL_DIR")
		_ = os.Unsetenv("WCA_AUTO_CALL_DIR")
		defer func() {
			if had {
				_ = os.Setenv("WCA_AUTO_CALL_DIR", old)
			} else {
				_ = os.Unsetenv("WCA_AUTO_CALL_DIR")
			}
		}()
		dir, err := autoCallDirectory()
		if err != nil || dir != AutoCallAudioDir {
			t.Fatalf("legacy default: %q %v", dir, err)
		}
		path, err := autoCallPoliciesPath()
		if err != nil || path != AutoCallPoliciesPath {
			t.Fatalf("legacy policy: %q %v", path, err)
		}
	})
	t.Run("private-override", func(t *testing.T) {
		dir := t.TempDir()
		t.Setenv("WCA_AUTO_CALL_DIR", dir)
		path, err := autoCallPoliciesPath()
		if err != nil || path != filepath.Join(dir, "auto-call-policies.json") {
			t.Fatalf("private path: %q %v", path, err)
		}
		p := AutoCallPolicy{Mode: "allow", ListsVersion: 1, Numbers: []string{"5511999999999"}, AllowedNumbers: []string{"5511999999999"}}
		if err := saveDevicePolicy(path, "device-a", p); err != nil {
			t.Fatal(err)
		}
		got, err := loadDevicePolicy(path, "device-a")
		if err != nil || got.Mode != "allow" {
			t.Fatalf("private policy: %v %v", got, err)
		}
		if _, err = os.Stat(path); err != nil {
			t.Fatal(err)
		}
	})
	t.Run("bad-override-fails-closed", func(t *testing.T) {
		for _, value := range []string{"", "relative/path", "/", " /invalid"} {
			t.Setenv("WCA_AUTO_CALL_DIR", value)
			if _, err := autoCallDirectory(); err == nil {
				t.Fatalf("accepted %q", value)
			}
			registry := newIncomingRegistry()
			if _, err := loadDevicePolicy(registry.policyPath, "device-a"); err == nil {
				t.Fatalf("registry accepted %q", value)
			}
			if _, err := openAutoAnswerMP3("/tmp/test.mp3"); err == nil {
				t.Fatalf("audio accepted %q", value)
			}
		}
	})
}
