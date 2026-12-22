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
    /** Um clique interativo e' de carrossel quando traz CardIndex ou ID carousel_N. */
    private static MotorFluxo.TipoEvento tipoDoInterativo(JSONObject p) {
        JSONObject i = p.optJSONObject("CarouselReply");
        if (i == null) i = p.optJSONObject("InteractiveReply");
        if (i == null) return MotorFluxo.TipoEvento.BOTAO;
        if (i.optInt("CardIndex", 0) > 0) return MotorFluxo.TipoEvento.CARROSSEL;
        String sel = i.optString("SelectedID", "");
        return sel.startsWith("carousel_") ? MotorFluxo.TipoEvento.CARROSSEL : MotorFluxo.TipoEvento.BOTAO;
    }

    /**
     * call.offer e call.terminate viram os gatilhos de chamada.
     *
     * Os dois payload sao montados a mao pela API e nao tem nada em comum com uma
     * mensagem: falta IsFromMe, falta ChatID, falta ID (o identificador e' CallID) e,
     * no call.terminate, falta ate o From -- quem ligou vai em TerminatedBy. Por isso o
     * ramo precisa ser lido ANTES da portaria que exige os campos da mensagem.
     *
     * Nao existe evento "chamada atendida": a API entrega a oferta e o fim. O tipo
     * (audio/video) so' vem na oferta, e o AutoRejected marca a chamada que o
     * auto-atendimento recusou antes de tocar.
     */
    private static Optional<MotorFluxo.Evento> lerChamada(JSONObject body, JSONObject p, String nomeEvento) {
        String account=body.optString("DeviceID", "").split("@",2)[0].split(":",2)[0];
        if (!account.matches("[0-9]{5,20}")) return Optional.empty();
        boolean encerrada="call.terminate".equals(nomeEvento);
        // Oferta: From. Fim: TerminatedBy (e' o JID do parceiro, nao "eu/eles").
        String autor=(encerrada ? p.optString("TerminatedBy", "") : p.optString("From", "")).trim();
        String group=p.optString("GroupJID", "").trim();
        boolean isGrupo=!group.isEmpty() && group.endsWith("@g.us");
        // A API devolve o numero sem sufixo quando nao resolveu o LID: completa com o
        // sufixo de conta normal, que e' o que a conversa do WhatsApp usa.
        String digitos=MotorFluxo.soDigitos(autor);
        if (!(autor.endsWith("@s.whatsapp.net") || autor.endsWith("@lid"))) {
            if (!digitos.matches("[0-9]{5,20}")) return Optional.empty();
            autor=digitos+"@s.whatsapp.net";
        }
        if (isGrupo && !group.matches("[0-9]{5,25}@g\\.us")) isGrupo=false;
        String conversa=isGrupo ? group : autor;
        String id=p.optString("CallID", "").trim();
        if (id.isEmpty()) id=p.optString("ID", "").trim();
        if (!id.matches("[0-9A-Za-z._-]{1,200}")) return Optional.empty();
        String tipoChamada=p.optString("CallType", "").trim().toLowerCase(Locale.ROOT);
        if (!tipoChamada.equals("audio") && !tipoChamada.equals("video")) tipoChamada="";
        boolean recusada=!encerrada && p.optBoolean("AutoRejected", false);
        String motivo=p.optString("ShutdownCauser", "").trim();
        if (motivo.length()>60 || !motivo.matches("[A-Za-z0-9_-]*")) motivo="";
        // O carimho da chamada vem no corpo do evento (nao no Payload): call.offer usa a
        // hora do protocolo e call.terminate a hora do envio. Sem ele vale o agora.
        long instante=0L;
        try { instante=java.time.Instant.parse(body.optString("Timestamp", "")).toEpochMilli(); } catch(Exception ignorado) {}
        if (instante<=0L) { try { instante=java.time.Instant.parse(p.optString("Timestamp", "")).toEpochMilli(); } catch(Exception ignorado) {} }
        if (instante<=0L && p.opt("Timestamp") instanceof Number) instante=((Number)p.opt("Timestamp")).longValue()*1000L;
        if (instante<=0L) instante=System.currentTimeMillis();
        return Optional.of(new MotorFluxo.Evento(account, conversa, autor, id,
            isGrupo ? MotorFluxo.Origem.GRUPO : MotorFluxo.Origem.INDIVIDUAL,
            encerrada ? MotorFluxo.TipoEvento.CHAMADA_ENCERRADA : MotorFluxo.TipoEvento.CHAMADA,
            false, "", List.of(), "", instante, "", tipoChamada, recusada, motivo));
    }

    public static Optional<MotorFluxo.Evento> ler(JSONObject body) {
        if (body == null) return Optional.empty();
        JSONObject p=body.optJSONObject("Payload");
        // Chamada tem payload proprio: lido antes da portaria das mensagens.
        String tipoEvento=body.opt("Event") instanceof String ? body.optString("Event", "") : "";
        if (p!=null && ("call.offer".equals(tipoEvento) || "call.terminate".equals(tipoEvento))) return lerChamada(body, p, tipoEvento);
        if (p==null || !(p.opt("IsFromMe") instanceof Boolean) || !(p.opt("IsGroup") instanceof Boolean)) return Optional.empty();
        if (!(body.opt("Event") instanceof String) || !(body.opt("DeviceID") instanceof String)
            || !(p.opt("Type") instanceof String) || !(p.opt("ChatID") instanceof String)
            || !(p.opt("From") instanceof String) || !(p.opt("ID") instanceof String)) return Optional.empty();
        String evento=body.optString("Event", ""), type=p.optString("Type", "");
        MotorFluxo.TipoEvento t;
        if ("message.poll_vote".equals(evento) && "PollResponseMessage".equals(type)) t=MotorFluxo.TipoEvento.RESPONDIDA_ENQUETE;
        // O webhook novo entrega a resposta ao status como evento proprio (status.response);
        // o antigo mandava "message" com Type StatusResponseMessage. Os dois valem.
        else if ("StatusResponseMessage".equals(type) && ("status.response".equals(evento) || "message".equals(evento))) {
            if (!p.has("QuotedStatusID") || p.optString("QuotedStatusID", "").trim().isEmpty()) return Optional.empty();
            t=MotorFluxo.TipoEvento.RESPONDIDA_STATUS;
        }
        // A referencia do Tasker entrega link e enquete tambem com nomes proprios (e a variante de grupo).
        else if ("message.revoked".equals(evento)) {
            // A partir da API 1.3.52 o aviso vem com Type "RevokedMessage".
            // A API anterior mandava "Unknown" (o corpo do protocolo nao tem
            // campo de conteudo); os dois nomes valem, para quem ainda estiver
            // com a versao antiga da API instalada.
            if (!"RevokedMessage".equals(type) && !"Unknown".equals(type)) return Optional.empty();
            t=MotorFluxo.TipoEvento.APAGADA;
        }
        else if ("message".equals(evento) || "message_group".equals(evento) || "link_message".equals(evento) || "link_message_group".equals(evento) || "poll_message".equals(evento)) {
            switch (type) {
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
                // Este Type tambem chega do carrossel em versoes antigas da API
                // (que reservava carousel_N no ID): o tipoDoInterativo separa os dois.
                case "ButtonsResponseMessage": t=tipoDoInterativo(p); break;
                // Escolha de uma linha da lista interativa (POST /send/list): o
                // Type vem como ListResponseMessage e o toque chega em ListReply
                // (SelectedID = row_id, Title = titulo da linha). Antes este Type
                // caia no default e o evento era descartado: um gatilho de botao
                // nunca disparava depois de uma lista.
                case "ListResponseMessage": t=tipoDoInterativo(p); break;
                // Clique em cartao de carrossel: a API marca o toque com um Type
                // proprio (os IDs reservados carousel_1..10 identificam a origem)
                // e manda CardIndex no InteractiveReply/CarouselReply.
                case "CarouselResponseMessage": t=MotorFluxo.TipoEvento.CARROSSEL; break;
                case "LocationMessage": case "LiveLocationMessage": t=MotorFluxo.TipoEvento.LOCALIZACAO; break;
                default: return Optional.empty();
            }
        } else return Optional.empty();
        String account=body.optString("DeviceID", "").split("@",2)[0].split(":",2)[0];
        String chat=p.optString("ChatID", ""), autor=p.optString("From", ""), id=p.optString("ID", "");
        boolean group=p.optBoolean("IsGroup");
        if (!account.matches("[0-9]{5,20}") || chat.trim().isEmpty() || autor.trim().isEmpty() || id.trim().isEmpty()) return Optional.empty();
        if (!(autor.endsWith("@s.whatsapp.net") || autor.endsWith("@lid"))) return Optional.empty();
        if (group != chat.endsWith("@g.us")) return Optional.empty();
        if (!group && !(chat.endsWith("@s.whatsapp.net") || chat.endsWith("@lid"))) return Optional.empty();
        List<String> votos = new ArrayList<>(); String original="";
        // A API manda junto do voto a pergunta, o titulo e TODAS as opcoes da
        // enquete (PollQuestion/PollOptions). Sao opcionais: API antiga ou voto
        // sem o dado em cache nao invalida o evento -- o gatilho so' compara
        // quando esses campos vem preenchidos.
        String enquetePergunta="", pollTitle=""; List<String> pollOptions=new ArrayList<>();
        if (t==MotorFluxo.TipoEvento.RESPONDIDA_ENQUETE) {
            original=p.optString("OriginalMessageID", ""); JSONArray arr=p.optJSONArray("PollVotes");
            if (original.trim().isEmpty() || arr==null || arr.length()==0 || arr.length()>20) return Optional.empty();
            for (int i=0;i<arr.length();i++) { Object v=arr.opt(i); if (!(v instanceof String) || ((String)v).trim().isEmpty()) return Optional.empty(); votos.add((String)v); }
            enquetePergunta=p.optString("PollQuestion", "").trim();
            pollTitle=p.optString("PollTitle", "").trim();
            JSONArray options=p.optJSONArray("PollOptions");
            if (options!=null && options.length()<=20) for (int i=0;i<options.length();i++) {
                Object o=options.opt(i); if (o instanceof String && !((String)o).trim().isEmpty()) pollOptions.add(((String)o).trim());
            }
            if (enquetePergunta.length()>300) return Optional.empty();
            if (pollTitle.length()>100) return Optional.empty();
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
        String bodyText=p.optString("Body", ""), botaoSelecionado="";
        // Resposta de carrossel nunca vira BOTAO: o gatilho de cartao tem numero,
        // e tratar o clique como botao comum acionaria os perfis errados.
        if (t==MotorFluxo.TipoEvento.BOTAO || t==MotorFluxo.TipoEvento.CARROSSEL) {
            // Carrossel tem um objeto proprio; InteractiveReply continua valendo
            // para os clientes que respondem pelo caminho generico.
            JSONObject resposta=p.optJSONObject("CarouselReply");
            if (resposta==null) resposta=p.optJSONObject("InteractiveReply");
            if (resposta==null) resposta=p.optJSONObject("ButtonsReply");
            // Lista interativa: a API manda o toque em ListReply (Title e' o
            // rotulo da linha escolhida, como SelectedText nos botoes).
            if (resposta==null) resposta=p.optJSONObject("ListReply");
            String idBotao=resposta==null ? "" : resposta.optString("SelectedID", "").trim();
            String textoBotao=resposta==null ? "" : resposta.optString("SelectedText", "").trim();
            if (textoBotao.isEmpty() && resposta!=null) textoBotao=resposta.optString("Title", "").trim();
            // Sem SelectedID mas com CardIndex: o ID do cartao e' reservado
            // (carousel_N), entao o numero basta para o gatilho comparar.
            // (Montado como texto, sem copiar o JSONObject: put lanca excecao checada.)
            if (t==MotorFluxo.TipoEvento.CARROSSEL && idBotao.isEmpty() && resposta!=null) {
                int indice=resposta.optInt("CardIndex", 0);
                if (indice>0 && indice<=MotorFluxo.MAX_IMAGENS_CARROSSEL) idBotao="carousel_" + indice;
            }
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
        return Optional.of(new MotorFluxo.Evento(account, chat, autor, id,
            group ? MotorFluxo.Origem.GRUPO : MotorFluxo.Origem.INDIVIDUAL, t, proprio,
            (t==MotorFluxo.TipoEvento.BOTAO || t==MotorFluxo.TipoEvento.CARROSSEL) ? botaoSelecionado : bodyText, votos, original, instante, extensao, confiavel, latitude, longitude, apagada, statusRespondido,
            enquetePergunta, pollTitle, pollOptions));
    }
}
