package whatsapp

import (
	"bytes"
	"context"
	"crypto/tls"
	"encoding/json"
	"fmt"
	"net/http"
	"time"

	"github.com/multihubandredye-prog/WCA-APK/api/config"
	pkgError "github.com/multihubandredye-prog/WCA-APK/api/pkg/error"
	"github.com/multihubandredye-prog/WCA-APK/api/pkg/utils"
	"github.com/sirupsen/logrus"
)

func submitWebhook(ctx context.Context, payload map[string]any, url string) error {
	// Configure HTTP client with optional TLS skip verification
	transport := &http.Transport{
		TLSClientConfig: &tls.Config{
			InsecureSkipVerify: config.WhatsappWebhookInsecureSkipVerify,
		},
	}
	client := &http.Client{
		Timeout:   10 * time.Second,
		Transport: transport,
	}

	// Wrap no mesmo formato produzido pelo proxy do Tasker
	// (recebido_em/origem/metodo/url_original/headers/body), para o
	// receiver do Tasker parsear o webhook diretamente, sem o proxy.
	wrapped := map[string]any{
		"recebido_em":  time.Now(),
		"origem":       "tasker",
		"metodo":       http.MethodPost,
		"url_original": "/Tasker",
		"headers":      http.Header{"Content-Type": []string{"application/json"}},
		"body":         payload,
	}
	postBody, err := json.Marshal(wrapped)
	if err != nil {
		return pkgError.WebhookError(fmt.Sprintf("Failed to marshal body: %v", err))
	}

	secretKey := []byte(config.WhatsappWebhookSecret)
	signature, err := utils.GetMessageDigestOrSignature(postBody, secretKey)
	if err != nil {
		return pkgError.WebhookError(fmt.Sprintf("error when create signature %v", err))
	}

	var attempt int
	// As tentativas sao configuraveis (WHATSAPP_WEBHOOK_MAX_ATTEMPTS /
	// --webhook-max-attempts). O padrao e 1: um unico envio, sem reentrega,
	// pois em consumidores locais (como o evento HTTP Request do Tasker) cada
	// POST dispara uma tarefa e o reenvio duplica o evento. O comportamento
	// antigo de ate 5 tentativas com backoff (1s, 2s, 4s, 8s) volta com 5.
	maxAttempts := config.WhatsappWebhookMaxAttempts
	if maxAttempts < 1 {
		maxAttempts = 1
	}
	var sleepDuration = 1 * time.Second

	for attempt = 0; attempt < maxAttempts; attempt++ {
		// A requisicao e recriada a cada tentativa ja com o body no construtor:
		// assim o cliente HTTP envia Content-Length. Criar a request com body
		// nil e trocar req.Body depois envia o corpo como chunked, formato que
		// servidores simples (como o evento HTTP Request Received do Tasker)
		// nao leem - por isso %http_request_body chegava vazia no Tasker quando
		// a API postava direto para ele.
		req, reqErr := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewBuffer(postBody))
		if reqErr != nil {
			return pkgError.WebhookError(fmt.Sprintf("error when create http object %v", reqErr))
		}
		req.Header.Set("Content-Type", "application/json")
		req.Header.Set("X-Hub-Signature-256", fmt.Sprintf("sha256=%s", signature))
		resp, err := client.Do(req)
		if err == nil {
			defer resp.Body.Close()
			if resp.StatusCode >= 200 && resp.StatusCode < 300 {
				logrus.Infof("Successfully submitted webhook on attempt %d", attempt+1)
				return nil
			}
			err = fmt.Errorf("webhook returned status %d", resp.StatusCode)
		}
		logrus.Warnf("Attempt %d to submit webhook failed: %v", attempt+1, err)
		if attempt < maxAttempts-1 {
			time.Sleep(sleepDuration)
			sleepDuration *= 2
		}
	}

	return pkgError.WebhookError(fmt.Sprintf("error when submit webhook after %d attempts: %v", attempt, err))
}
