package whatsapp

import (
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// Vídeo de resposta da caixa postal (pedido de 20/12): quando a política trata
// chamadas de vídeo e há um vídeo configurado, a chamada é ATENDIDA e o vídeo é
// exibido para quem chamou (com o áudio da caixa postal por cima, se existir),
// em vez de encerrada. O meowcaller não mexe em pixels: ele carrega quadros
// H.264 (Annex-B) já codificados. Então o arquivo escolhido é convertido uma
// única vez pelo ffmpeg (o mesmo preparado pelo aplicativo em WCA_FFMPEG_BIN) e
// depois enviado quadro a quadro, no ritmo do relógio, repetindo enquanto a
// chamada durar.

const (
	answerVideoLargura = 640
	answerVideoAltura  = 480
	answerVideoFPS     = 15
	answerVideoMaximo  = 100_000_000 // 100 MB, igual ao limite de vídeo do app
	answerVideoFalhas  = 20          // quadros seguidos com erro até desistir
	answerVideoSubindo = 40          // 10 s esperando a mídia de vídeo subir antes de desistir
)

// videoAnswerCall é a fatia da *meowcaller.Call usada para exibir o vídeo.
type videoAnswerCall interface {
	SendVideoWithDuration(accessUnit []byte, duration time.Duration) error
	OnVideoKeyframeRequest(fn func())
	SetVideoEnabled(enabled bool) error
}

// videoAU é uma unidade de acesso (um quadro) dentro do fluxo Annex-B.
type videoAU struct {
	off, size int64
	idr       bool
}

// preparedVideo é o vídeo convertido, pronto para envio: o arquivo .h264 e o
// índice de quadros (com os quadros-chave marcados para o pedido de keyframe).
type preparedVideo struct {
	file string
	aus  []videoAU
	step time.Duration
}

// splitAnnexBAU agrupa um fluxo H.264 Annex-B em unidades de acesso. A regra: os
// NALs não-VCL (SPS/PPS/SEI/AUD) acompanham o VCL seguinte; um VCL depois de VCL
// fecha a unidade anterior; AUD fecha e abre unidade. O codificador usado aqui
// produz um slice por quadro, então a regra é exata para o que o ffmpeg gera.
func splitAnnexBAU(data []byte) []videoAU {
	type nalu struct {
		off, end int64
		typ      int
	}
	var nals []nalu
	pos := 0
	for pos < len(data)-3 {
		sc, pay := -1, -1
		if data[pos] == 0 && data[pos+1] == 0 {
			if data[pos+2] == 1 {
				sc, pay = pos, pos+3
			} else if pos+4 <= len(data) && data[pos+2] == 0 && data[pos+3] == 1 {
				sc, pay = pos, pos+4
			}
		}
		if sc < 0 {
			pos++
			continue
		}
		if pay >= len(data) {
			break
		}
		if len(nals) > 0 {
			nals[len(nals)-1].end = int64(sc)
		}
		nals = append(nals, nalu{off: int64(sc), end: int64(len(data)), typ: int(data[pay] & 0x1f)})
		pos = pay + 1
	}
	var aus []videoAU
	var inicio int64 = -1
	vcl, idr := false, false
	fechar := func(fim int64) {
		if inicio >= 0 && fim > inicio {
			aus = append(aus, videoAU{off: inicio, size: fim - inicio, idr: idr})
		}
		inicio, vcl, idr = -1, false, false
	}
	for _, n := range nals {
		ehVCL := n.typ >= 1 && n.typ <= 5
		if n.typ == 9 { // access unit delimiter
			fechar(n.off)
			inicio = n.off
			continue
		}
		if ehVCL && vcl {
			fechar(n.off)
		}
		if inicio < 0 {
			inicio = n.off
		}
		if ehVCL {
			vcl = true
			if n.typ == 5 {
				idr = true
			}
		}
	}
	fechar(int64(len(data)))
	return aus
}

// ffmpegResposta acha o ffmpeg: o preparado pelo aplicativo (WCA_FFMPEG_BIN) ou
// o do PATH.
func ffmpegResposta() (string, error) {
	if p := strings.TrimSpace(os.Getenv("WCA_FFMPEG_BIN")); p != "" {
		if st, err := os.Stat(p); err == nil && !st.IsDir() {
			return p, nil
		}
	}
	return exec.LookPath("ffmpeg")
}

var (
	answerVideoMu    sync.Mutex
	answerVideoCache = map[string]struct {
		mtime time.Time
		size  int64
		pv    *preparedVideo
	}{}
)

// openAnswerVideo abre (e converte uma única vez) o vídeo de resposta. Variável
// para os testes trocarem sem chamar o ffmpeg.
var openAnswerVideo = prepareAnswerVideo

func prepareAnswerVideo(path string) (*preparedVideo, error) {
	path = strings.TrimSpace(path)
	if path == "" {
		return nil, errors.New("vídeo de resposta não configurado")
	}
	if !filepath.IsAbs(path) {
		return nil, errors.New("o caminho do vídeo deve ser absoluto")
	}
	if ext := strings.ToLower(filepath.Ext(path)); ext != ".mp4" && ext != ".mkv" &&
		ext != ".webm" && ext != ".mov" && ext != ".avi" && ext != ".m4v" {
		return nil, errors.New("formato de vídeo não suportado")
	}
	raizes := []string{"/storage/emulated/0"}
	if dir, err := autoCallDirectory(); err == nil {
		raizes = append(raizes, dir)
	}
	resolvido, err := filepath.EvalSymlinks(path)
	if err != nil {
		return nil, errors.New("arquivo de vídeo não encontrado")
	}
	permitido := false
	for _, raiz := range raizes {
		raizResolvido, err := filepath.EvalSymlinks(raiz)
		if err != nil {
			continue
		}
		rel, err := filepath.Rel(raizResolvido, resolvido)
		if err == nil && rel != ".." && !strings.HasPrefix(rel, ".."+string(filepath.Separator)) && !filepath.IsAbs(rel) {
			permitido = true
			break
		}
	}
	if !permitido {
		return nil, errors.New("o vídeo deve estar no armazenamento do aparelho ou na pasta da caixa postal")
	}
	info, err := os.Stat(resolvido)
	if err != nil || !info.Mode().IsRegular() || info.Size() <= 0 || info.Size() > answerVideoMaximo {
		return nil, errors.New("vídeo vazio, inacessível ou maior que 100 MB")
	}

	answerVideoMu.Lock()
	defer answerVideoMu.Unlock()
	if antigo, ok := answerVideoCache[resolvido]; ok && antigo.mtime == info.ModTime() && antigo.size == info.Size() {
		return antigo.pv, nil
	}

	ffmpeg, err := ffmpegResposta()
	if err != nil {
		return nil, errors.New("ffmpeg não encontrado para converter o vídeo")
	}
	temp, err := os.CreateTemp("", "wca-video-*.h264")
	if err != nil {
		return nil, fmt.Errorf("não foi possível preparar o vídeo: %w", err)
	}
	defer temp.Close()
	escala := fmt.Sprintf("scale=%d:%d:force_original_aspect_ratio=decrease,pad=%d:%d:(ow-iw)/2:(oh-ih)/2",
		answerVideoLargura, answerVideoAltura, answerVideoLargura, answerVideoAltura)
	cmd := exec.Command(ffmpeg, "-y", "-nostdin", "-loglevel", "error", "-i", resolvido,
		"-an", "-c:v", "libx264", "-profile:v", "constrained_baseline", "-level:v", "3.0",
		"-bf", "0", "-g", fmt.Sprint(answerVideoFPS), "-r", fmt.Sprint(answerVideoFPS),
		"-sc_threshold", "0", "-pix_fmt", "yuv420p", "-vf", escala, "-f", "h264", temp.Name())
	if saida, err := cmd.CombinedOutput(); err != nil {
		_ = os.Remove(temp.Name())
		return nil, fmt.Errorf("falha ao converter o vídeo: %v: %s", err, strings.TrimSpace(string(saida)))
	}
	dados, err := os.ReadFile(temp.Name())
	if err != nil {
		_ = os.Remove(temp.Name())
		return nil, fmt.Errorf("vídeo convertido ilegível: %w", err)
	}
	aus := splitAnnexBAU(dados)
	if len(aus) == 0 {
		_ = os.Remove(temp.Name())
		return nil, errors.New("o vídeo convertido não tem quadros")
	}
	pv := &preparedVideo{file: temp.Name(), aus: aus, step: time.Second / answerVideoFPS}
	answerVideoCache[resolvido] = struct {
		mtime time.Time
		size  int64
		pv    *preparedVideo
	}{mtime: info.ModTime(), size: info.Size(), pv: pv}
	return pv, nil
}

// feedAnswerVideo envia o vídeo em laço enquanto a chamada durar: um quadro a
// cada pv.step, reenviando do próximo quadro-chave quando o outro lado pedir.
func feedAnswerVideo(call videoAnswerCall, pv *preparedVideo, done <-chan struct{}) {
	var pediu int32
	call.OnVideoKeyframeRequest(func() { atomic.StoreInt32(&pediu, 1) })
	f, err := os.Open(pv.file)
	if err != nil {
		return
	}
	defer f.Close()
	falhas := 0
	subindo := 0
	for {
		for _, au := range pv.aus {
			select {
			case <-done:
				return
			default:
			}
			if atomic.LoadInt32(&pediu) == 1 && !au.idr {
				continue
			}
			buf := make([]byte, au.size)
			if _, err := f.ReadAt(buf, au.off); err != nil {
				return
			}
			if err := call.SendVideoWithDuration(buf, pv.step); err != nil {
				// "no active video media" = a mídia de vídeo ainda está subindo:
				// espera (250 ms, até 10 s) sem contar como falha. Outras falhas
				// seguidas desistem como antes.
				if strings.Contains(err.Error(), "no active video media") {
					subindo++
					if subindo > answerVideoSubindo {
						return
					}
					select {
					case <-done:
						return
					case <-time.After(250 * time.Millisecond):
					}
					continue
				}
				falhas++
				if falhas >= answerVideoFalhas {
					return
				}
				select {
				case <-done:
					return
				case <-time.After(pv.step):
				}
				continue
			}
			subindo = 0
			falhas = 0
			if au.idr {
				atomic.StoreInt32(&pediu, 0)
			}
			select {
			case <-done:
				return
			case <-time.After(pv.step):
			}
		}
	}
}
