package com.wca.independente.tarefas;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Conversão conservadora do webhook já autenticado; não faz envios nem grava estado. */
public final class InterpretadorEvento {
    private InterpretadorEvento() {}
    /** A API troca o tipo por QuoteMessage em respostas; o tipo real é recuperado pelas chaves de mídia. */
    private static MotorFluxo.TipoEvento tipoResposta(JSONObject p) {
        if (p.has("VideoNote") || p.has("Video")) return MotorFluxo.TipoEvento.VIDEO;
        if (p.has("Image")) return MotorFluxo.TipoEvento.IMAGEM;
        if (p.has("Audio")) return MotorFluxo.TipoEvento.AUDIO;
        if (p.has("Document")) return MotorFluxo.TipoEvento.DOCUMENTO;
        if (p.has("Sticker")) return MotorFluxo.TipoEvento.FIGURINHA;
        return MotorFluxo.TipoEvento.TEXTO;
    }
    public static Optional<MotorFluxo.Evento> ler(JSONObject body) {
        if (body == null) return Optional.empty();
        JSONObject p=body.optJSONObject("Payload");
        if (p==null || !(p.opt("IsFromMe") instanceof Boolean) || !(p.opt("IsGroup") instanceof Boolean)) return Optional.empty();
        if (!(body.opt("Event") instanceof String) || !(body.opt("DeviceID") instanceof String)
            || !(p.opt("Type") instanceof String) || !(p.opt("ChatID") instanceof String)
            || !(p.opt("From") instanceof String) || !(p.opt("ID") instanceof String)) return Optional.empty();
        String evento=body.optString("Event", ""), tipo=p.optString("Type", "");
        MotorFluxo.TipoEvento t;
        if ("message.poll_vote".equals(evento) && "PollResponseMessage".equals(tipo)) t=MotorFluxo.TipoEvento.RESPONDIDA_ENQUETE;
        // O webhook novo entrega a resposta ao status como evento proprio (status.response);
        // o antigo mandava "message" com Type StatusResponseMessage. Os dois valem.
        else if ("StatusResponseMessage".equals(tipo) && ("status.response".equals(evento) || "message".equals(evento))) {
            if (!p.has("QuotedStatusID") || p.optString("QuotedStatusID", "").trim().isEmpty()) return Optional.empty();
            t=MotorFluxo.TipoEvento.RESPONDIDA_STATUS;
        }
        // A referencia do Tasker entrega link e enquete tambem com nomes proprios (e a variante de grupo).
        else if ("message.revoked".equals(evento)) {
            // A referencia entrega Type "Unknown" no aviso de mensagem apagada.
            if (!"Unknown".equals(tipo)) return Optional.empty();
            t=MotorFluxo.TipoEvento.APAGADA;
        }
        else if ("message".equals(evento) || "message_group".equals(evento) || "link_message".equals(evento) || "link_message_group".equals(evento) || "poll_message".equals(evento)) {
            switch (tipo) {
                case "Message": t=MotorFluxo.TipoEvento.TEXTO; break;
                case "LinkMessage": t=MotorFluxo.TipoEvento.LINK; break;
                case "QuoteMessage": t=tipoResposta(p); break;
                case "ImageMessage": t=MotorFluxo.TipoEvento.IMAGEM; break;
                case "AudioMessage": t=MotorFluxo.TipoEvento.AUDIO; break;
                case "VideoMessage": case "VideoNoteMessage": t=MotorFluxo.TipoEvento.VIDEO; break;
                case "DocumentMessage": t=MotorFluxo.TipoEvento.DOCUMENTO; break;
                case "StickerMessage": t=MotorFluxo.TipoEvento.FIGURINHA; break;
                case "PollMessage": t=MotorFluxo.TipoEvento.ENQUETE; break;
                // Clique num botao interativo: a API entrega o toque como
                // "ButtonsResponseMessage" (Type do payload). O ID e o texto
                // escolhidos vao em InteractiveReply e viram o `texto` do evento,
                // que e' o que o gatilho Clique em botao compara.
                case "ButtonsResponseMessage": t=MotorFluxo.TipoEvento.BOTAO; break;
                case "LocationMessage": case "LiveLocationMessage": t=MotorFluxo.TipoEvento.LOCALIZACAO; break;
                default: return Optional.empty();
            }
        } else return Optional.empty();
        String conta=body.optString("DeviceID", "").split("@",2)[0].split(":",2)[0];
        String chat=p.optString("ChatID", ""), autor=p.optString("From", ""), id=p.optString("ID", "");
        boolean grupo=p.optBoolean("IsGroup");
        if (!conta.matches("[0-9]{5,20}") || chat.trim().isEmpty() || autor.trim().isEmpty() || id.trim().isEmpty()) return Optional.empty();
        if (!(autor.endsWith("@s.whatsapp.net") || autor.endsWith("@lid"))) return Optional.empty();
        if (grupo != chat.endsWith("@g.us")) return Optional.empty();
        if (!grupo && !(chat.endsWith("@s.whatsapp.net") || chat.endsWith("@lid"))) return Optional.empty();
        List<String> votos = new ArrayList<>(); String original="";
        if (t==MotorFluxo.TipoEvento.RESPONDIDA_ENQUETE) {
            original=p.optString("OriginalMessageID", ""); JSONArray arr=p.optJSONArray("PollVotes");
            if (original.trim().isEmpty() || arr==null || arr.length()==0 || arr.length()>20) return Optional.empty();
            for (int i=0;i<arr.length();i++) { Object v=arr.opt(i); if (!(v instanceof String) || ((String)v).trim().isEmpty()) return Optional.empty(); votos.add((String)v); }
        }
        // A extensão informa o filtro de formato; valor desconhecido ou não confiável jamais aciona.
        // Imagens JPEG reais chegam como .jpeg; .jpg indica a suposição da API quando o tipo é vazio.
        String extensao=""; boolean confiavel=false;
        String bruto=p.optString("Extension", "").trim().toLowerCase(Locale.ROOT);
        if (bruto.matches("\\.[a-z0-9]{1,10}")) {
            String c=MotorFluxo.canonico(bruto);
            switch (t) {
                case IMAGEM:
                    if (!bruto.equals(".jpg") && MotorFluxo.FORMATOS_IMAGEM.contains(c)) { extensao=c; confiavel=true; }
                    break;
                case VIDEO:
                    if (MotorFluxo.FORMATOS_VIDEO.contains(c)) { extensao=c; confiavel=true; }
                    break;
                case AUDIO:
                    if (!c.equals(".enc") && MotorFluxo.FORMATOS_AUDIO.contains(c)) { extensao=c; confiavel=true; }
                    break;
                case DOCUMENTO: extensao=c; confiavel=true; break;
                case FIGURINHA:
                    if (c.equals(".webp")) { extensao=c; confiavel=true; }
                    break;
                default: break;
            }
        }
        double latitude=Double.NaN, longitude=Double.NaN; String apagada="";
        if (t==MotorFluxo.TipoEvento.LOCALIZACAO) {
            // A API entrega Latitude/Longitude como numero; qualquer valor fora do intervalo invalida o evento.
            if (!(p.opt("Latitude") instanceof Number) || !(p.opt("Longitude") instanceof Number)) return Optional.empty();
            latitude=p.optDouble("Latitude", Double.NaN); longitude=p.optDouble("Longitude", Double.NaN);
            if (Double.isNaN(latitude) || Double.isNaN(longitude) || latitude < -90 || latitude > 90
                || longitude < -180 || longitude > 180) return Optional.empty();
        } else if (t==MotorFluxo.TipoEvento.APAGADA) {
            apagada=p.optString("RevokedMessageID", "");
            if (!apagada.matches("[0-9A-Za-z._-]{1,200}")) return Optional.empty();
        }
        // Botao: o ID e o texto exibido chegam em InteractiveReply. O evento leva
        // os dois no campo de texto, separados por quebra de linha, para o gatilho
        // casar por qualquer um deles (o que o cliente devolver).
        String corpo=p.optString("Body", ""), botaoSelecionado="";
        if (t==MotorFluxo.TipoEvento.BOTAO) {
            JSONObject resposta=p.optJSONObject("InteractiveReply");
            if (resposta==null) resposta=p.optJSONObject("ButtonsReply");
            String idBotao=resposta==null ? "" : resposta.optString("SelectedID", "").trim();
            String textoBotao=resposta==null ? "" : resposta.optString("SelectedText", "").trim();
            if (textoBotao.isEmpty() && resposta!=null) textoBotao=resposta.optString("Title", "").trim();
            if (idBotao.isEmpty() && textoBotao.isEmpty()) return Optional.empty();
            // Limite defensivo: IDs e textos de botao sao curtos.
            if (idBotao.length()>200 || textoBotao.length()>200) return Optional.empty();
            // Os dois separados por uma quebra de linha (nao por "|", que aparece em
            // IDs de botao): o MotorFluxo testa cada parte.
            botaoSelecionado = idBotao.isEmpty() ? textoBotao
                : textoBotao.isEmpty() ? idBotao : idBotao + "\n" + textoBotao;
        }
        String statusRespondido="";
        if (t==MotorFluxo.TipoEvento.RESPONDIDA_STATUS) {
            statusRespondido=p.optString("QuotedStatusID", "").trim();
            if (!statusRespondido.matches("[0-9A-Za-z._-]{1,200}")) return Optional.empty();
        }
        long instante; try { instante=java.time.Instant.parse(p.optString("Timestamp", "")).toEpochMilli(); } catch(Exception ex) { return Optional.empty(); }
        // Mensagem apagada vale para qualquer pessoa: o IsFromMe do aviso é de quem apagou,
        // então o gatilho nunca é descartado por "mensagem própria".
        boolean proprio = t == MotorFluxo.TipoEvento.APAGADA ? false : p.optBoolean("IsFromMe");
        return Optional.of(new MotorFluxo.Evento(conta, chat, autor, id,
            grupo ? MotorFluxo.Origem.GRUPO : MotorFluxo.Origem.INDIVIDUAL, t, proprio,
            t==MotorFluxo.TipoEvento.BOTAO ? botaoSelecionado : corpo, votos, original, instante, extensao, confiavel, latitude, longitude, apagada, statusRespondido));
    }
}
