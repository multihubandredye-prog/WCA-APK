package usecase

// O mesmo binário roda em dois lugares:
//   - dentro do aplicativo Android, que define WCA_FFMPEG_BIN apontando para o
//     ffmpeg que ele mesmo instala;
//   - no Tasker, sem a variável, usando o "ffmpeg" do PATH.
// No Android o ffmpeg só inicia pelo linker64 e espera "ffmpeg" como primeiro argumento.

import (
	"context"
	"os"
	"os/exec"
)

const wcaLinker64 = "/system/bin/linker64"

func wcaFFmpegAlvo() string {
	if v := os.Getenv("WCA_FFMPEG_BIN"); v != "" {
		return v
	}
	return "ffmpeg"
}

func wcaFFmpegCmd(args ...string) *exec.Cmd {
	alvo := wcaFFmpegAlvo()
	if alvo == "ffmpeg" {
		return exec.Command("ffmpeg", args...)
	}
	return exec.Command(wcaLinker64, append([]string{alvo, "ffmpeg"}, args...)...)
}

func wcaFFmpegCmdCtx(ctx context.Context, args ...string) *exec.Cmd {
	alvo := wcaFFmpegAlvo()
	if alvo == "ffmpeg" {
		return exec.CommandContext(ctx, "ffmpeg", args...)
	}
	return exec.CommandContext(ctx, wcaLinker64, append([]string{alvo, "ffmpeg"}, args...)...)
}
