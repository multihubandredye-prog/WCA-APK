package validations

import "testing"

func TestValidateRejectCall(t *testing.T) {
	cases := []struct {
		nome    string
		jid     string
		callID  string
		querErr bool
	}{
		{"aceita JID completo", "5581912345678@s.whatsapp.net", "ABC123", false},
		{"aceita LID", "123456789@lid", "ABC123", false},
		{"aceita grupo", "123456789012345678-1234567890@g.us", "ABC123", false},
		{"recusa quem esta vazio", "", "ABC123", true},
		{"recusa so espaco", "   ", "ABC123", true},
		{"recusa call id vazio", "5581912345678@s.whatsapp.net", "", true},
		{"recusa call id com espaco", "5581912345678@s.whatsapp.net", "AB C123", true},
		{"recusa call id com barra", "5581912345678@s.whatsapp.net", "AB/C", true},
		{"aceita call id com traco ponto sublinhado", "5581912345678@s.whatsapp.net", "A1_b-c.d", false},
	}
	for _, c := range cases {
		t.Run(c.nome, func(t *testing.T) {
			err := ValidateRejectCall(c.jid, c.callID)
			if c.querErr && err == nil {
				t.Fatalf("expected an error for caller_jid=%q call_id=%q", c.jid, c.callID)
			}
			if !c.querErr && err != nil {
				t.Fatalf("unexpected error for caller_jid=%q call_id=%q: %v", c.jid, c.callID, err)
			}
		})
	}
}
