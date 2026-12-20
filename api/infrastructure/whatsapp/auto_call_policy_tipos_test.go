package whatsapp

import (
	"encoding/json"
	"testing"
)

// call_types (pedido de 20/12): o usuario escolhe o que a caixa postal trata.
// Audio tratado = atender com o recado; video tratado = encerrar. O padrao
// (vazio ou valor desconhecido) trata os dois.
func TestPolicyCallTypesTrataOsDoisPorPadrao(t *testing.T) {
	for _, v := range []string{"", "audio_video", "desconhecido"} {
		p := AutoCallPolicy{CallTypes: v}
		if !p.TrataAudio() {
			t.Fatalf("call_types=%q deveria tratar chamadas de audio", v)
		}
		if !p.TrataVideo() {
			t.Fatalf("call_types=%q deveria tratar chamadas de video", v)
		}
	}
}

func TestPolicyCallTypesSoAudioDeixaVideoTocar(t *testing.T) {
	p := AutoCallPolicy{CallTypes: "audio"}
	if !p.TrataAudio() {
		t.Fatal("call_types=audio deve atender chamadas de audio")
	}
	if p.TrataVideo() {
		t.Fatal("call_types=audio NAO deve encerrar chamadas de video")
	}
}

func TestPolicyCallTypesSoVideoDeixaAudioTocar(t *testing.T) {
	p := AutoCallPolicy{CallTypes: "video"}
	if p.TrataAudio() {
		t.Fatal("call_types=video NAO deve atender chamadas de audio")
	}
	if !p.TrataVideo() {
		t.Fatal("call_types=video deve encerrar chamadas de video")
	}
}

func TestPolicyCallTypesSobreviveAoJSON(t *testing.T) {
	b, err := json.Marshal(AutoCallPolicy{Mode: "all", CallTypes: "video"})
	if err != nil {
		t.Fatal(err)
	}
	var volta AutoCallPolicy
	if err := json.Unmarshal(b, &volta); err != nil {
		t.Fatal(err)
	}
	if volta.CallTypes != "video" {
		t.Fatalf("call_types nao sobreviveu ao JSON: %q", volta.CallTypes)
	}
}
