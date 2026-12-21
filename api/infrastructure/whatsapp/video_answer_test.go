package whatsapp

import (
	"os"
	"sync/atomic"
	"testing"
	"time"

	"github.com/multihubandredye-prog/WCA-APK/api/config"
	"github.com/purpshell/meowcaller"
)

func nalTeste(tipo int, corpo ...byte) []byte {
	return append([]byte{0, 0, 0, 1, byte(tipo & 0x1f)}, corpo...)
}

func TestSplitAnnexBAU(t *testing.T) {
	// quadro 1: SPS+PPS+IDR; quadro 2: P; quadro 3: AUD+P
	var dados []byte
	dados = append(dados, nalTeste(7, 0x42)...)
	dados = append(dados, nalTeste(8, 0xce)...)
	dados = append(dados, nalTeste(5, 0x88, 0x84)...)
	dados = append(dados, nalTeste(1, 0x9a)...)
	dados = append(dados, nalTeste(9, 0x10)...)
	dados = append(dados, nalTeste(1, 0x21)...)
	aus := splitAnnexBAU(dados)
	if len(aus) != 3 {
		t.Fatalf("esperava 3 quadros, veio %d: %+v", len(aus), aus)
	}
	if !aus[0].idr || aus[1].idr || aus[2].idr {
		t.Fatalf("marcacao de quadro-chave errada: %+v", aus)
	}
	if aus[0].off != 0 || aus[0].off+aus[0].size != aus[1].off ||
		aus[1].off+aus[1].size != aus[2].off || aus[2].off+aus[2].size != int64(len(dados)) {
		t.Fatalf("cobertura de bytes errada: %+v (total %d)", aus, len(dados))
	}
}

type fakeVideoInbound struct {
	fakeInbound
	enviados     atomic.Int32
	keyframes    atomic.Int32
	cameraLigada atomic.Int32
}

func (c *fakeVideoInbound) SendVideoWithDuration([]byte, time.Duration) error {
	c.enviados.Add(1)
	return nil
}
func (c *fakeVideoInbound) OnVideoKeyframeRequest(func()) { c.keyframes.Add(1) }
func (c *fakeVideoInbound) SetVideoEnabled(enabled bool) error {
	if enabled {
		c.cameraLigada.Add(1)
	}
	return nil
}

func videoPreparadoDeTeste(t *testing.T) *preparedVideo {
	t.Helper()
	var dados []byte
	dados = append(dados, nalTeste(7, 0x42)...)
	dados = append(dados, nalTeste(8, 0xce)...)
	dados = append(dados, nalTeste(5, 0x88)...)
	dados = append(dados, nalTeste(1, 0x9a)...)
	dados = append(dados, nalTeste(1, 0x21)...)
	f, err := os.CreateTemp(t.TempDir(), "video-*.h264")
	if err != nil {
		t.Fatal(err)
	}
	if _, err := f.Write(dados); err != nil {
		t.Fatal(err)
	}
	if err := f.Close(); err != nil {
		t.Fatal(err)
	}
	return &preparedVideo{file: f.Name(), aus: splitAnnexBAU(dados), step: time.Millisecond}
}

func TestAutoAnswerVideoSemVideoConfiguradoEncerra(t *testing.T) {
	config.WhatsappAutoRejectCall = false
	config.WhatsappAutoAnswerCall = false
	antigo := config.WhatsappAutoAnswerVideo
	config.WhatsappAutoAnswerVideo = ""
	defer func() { config.WhatsappAutoAnswerVideo = antigo }()
	r := newIncomingRegistry()
	c := &fakeInbound{id: "v1", video: true}
	r.register(c)
	r.noteOffer("v1", false, true)
	r.autoAnswer("v1", "", func(string) (meowcaller.AudioSource, error) { return &fakeAudio{}, nil })
	if c.answers.Load() != 0 || c.hangups.Load() != 1 {
		t.Fatalf("sem video configurado a chamada de video deve ser encerrada: respostas=%d encerramentos=%d",
			c.answers.Load(), c.hangups.Load())
	}
}

func TestAutoAnswerVideoComVideoAtendeEEnviaQuadros(t *testing.T) {
	config.WhatsappAutoRejectCall = false
	config.WhatsappAutoAnswerCall = false
	antigoTexto := config.WhatsappAutoAnswerVideo
	config.WhatsappAutoAnswerVideo = "/qualquer/video.mp4"
	defer func() { config.WhatsappAutoAnswerVideo = antigoTexto }()
	pv := videoPreparadoDeTeste(t)
	antiga := openAnswerVideo
	openAnswerVideo = func(string) (*preparedVideo, error) { return pv, nil }
	defer func() { openAnswerVideo = antiga }()
	r := newIncomingRegistry()
	c := &fakeVideoInbound{fakeInbound: fakeInbound{id: "v2", video: true}}
	r.register(c)
	r.noteOffer("v2", false, true)
	r.autoAnswer("v2", "", func(string) (meowcaller.AudioSource, error) { return &fakeAudio{}, nil })
	fim := time.Now().Add(2 * time.Second)
	for c.enviados.Load() == 0 && time.Now().Before(fim) {
		time.Sleep(5 * time.Millisecond)
	}
	if c.answers.Load() != 1 {
		t.Fatalf("a chamada de video devia ser atendida uma vez: %d", c.answers.Load())
	}
	if c.cameraLigada.Load() == 0 {
		t.Fatal("a camera local devia ser ligada (SetVideoEnabled) antes de enviar os quadros")
	}
	if c.enviados.Load() == 0 {
		t.Fatal("nenhum quadro de video foi enviado")
	}
	if c.hangups.Load() != 0 {
		t.Fatalf("nao devia encerrar enquanto envia o video: %d", c.hangups.Load())
	}
	if c.keyframes.Load() == 0 {
		t.Fatal("o pedido de quadro-chave nao foi registrado")
	}
	r.clear()
}
