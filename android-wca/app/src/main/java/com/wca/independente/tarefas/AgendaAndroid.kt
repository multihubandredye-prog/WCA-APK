package com.wca.independente.tarefas

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.wca.independente.ServicoApi
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.util.concurrent.Executors

/** Alarmes são recriados a partir do arquivo privado. Ocorrências atrasadas são descartadas. */
object AgendaAndroid {
    private const val PREF="agenda_android"
    private fun alarme(c: Context)=c.getSystemService(AlarmManager::class.java)
    fun permitido(c:Context)=Build.VERSION.SDK_INT<31 || alarme(c).canScheduleExactAlarms()
    private fun pendente(c:Context,id:String,rev:String="",quando:Long=0):PendingIntent {
        val intent=Intent(c,AlarmePerfilReceiver::class.java).setData(Uri.Builder().scheme("wca-agenda").authority("perfil").appendPath(id).build())
            .putExtra("id",id).putExtra("rev",rev).putExtra("quando",quando)
        return PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    internal fun proxima(f:JSONObject, agora:Instant, zona:ZoneId):Instant? {
        val hora=LocalTime.parse(f.getString("horaAgendada"));val modo=f.optString("modoAgendamento","SEMANAL")
        return if(modo=="UNICA") {
            val local=LocalDate.parse(f.getString("dataAgendada")).atTime(hora)
            val offsets=zona.rules.getValidOffsets(local)
            if(offsets.isEmpty()) null else local.toInstant(offsets[0]).takeIf { it.isAfter(agora) }
        } else {
            require(modo=="SEMANAL");val diasRaw=f.getJSONArray("diasAgendamento");val dias=(0 until diasRaw.length()).map { diasRaw.getInt(it) }.toSet()
            val intervalo=f.optInt("intervaloAgendamento",0);val fimTxt=f.optString("horaFimAgendamento","")
            val fim=if(fimTxt.matches(Regex("[0-2][0-9]:[0-5][0-9]"))) LocalTime.parse(fimTxt) else null
            if(intervalo in 1..720 && fim!=null && fim.isAfter(hora)) {
                val slots=mutableListOf<LocalTime>();var t=hora
                while(!t.isAfter(fim)) { slots.add(t);t=t.plusMinutes(intervalo.toLong()) }
                return AgendaSemanal.proximaHorarios(agora,zona,slots,dias)
            }
            return AgendaSemanal.proxima(agora,zona,hora,dias)
        }
    }
    internal fun proximaFaixa(f:JSONObject, agora:Instant, zona:ZoneId):Instant? = runCatching {
        val ini=LocalTime.parse(f.getString("horarioInicio"));val fim=LocalTime.parse(f.getString("horarioFim"))
        val iv=f.optInt("intervaloFaixaMin",0)
        // Inicio = Fim e' UM envio por dia naquele horario (o AgendaSemanal ja'
        // trata assim); nesse caso o "A cada" nao e' obrigatorio. Sem repeticao
        // e com inicio diferente do fim o alarme nao existe.
        val umPorDia=ini.equals(fim)
        if(iv !in 1..1440 && !umPorDia) return null
        val diasRaw=f.optJSONArray("diasAtivos") ?: JSONArray()
        AgendaSemanal.proximaFaixa(agora,zona,ini,fim,if(iv in 1..1440) iv else 1,(0 until diasRaw.length()).map { diasRaw.getInt(it) }.toSet())
    }.getOrNull()
    /**
     * Ocorrencia que ficou em EXECUTANDO (o processo morreu no meio do envio).
     *
     * Retoma de onde parou: `agenda_feitas` guarda cada destino ja' confirmado, e
     * a reserva de envio (gravada antes do POST) impede repetir a mensagem que
     * saiu mas cujo id nao chegou. Antes, a ocorrencia ficava travada em EXECUTANDO
     * e o perfil parava de rodar sem nenhum aviso.
     */
    @Synchronized fun retomarPendentes(c:Context) {
        if(!permitido(c)) return
        val app=c.applicationContext
        val dbh=BancoTarefas(app)
        for((id,rev,quando) in dbh.ocorrenciasPendentes()) {
            val agora=System.currentTimeMillis()
            // Muito antiga (mais de 1 h) nao vale mais: fecha para nao repetir envio velho.
            if(agora-quando>3_600_000L) { runCatching { dbh.finalizarOcorrencia(id,rev,quando,false) }; continue }
            val cfg=LeitorFluxos.ler(app).firstOrNull { it.fluxo.id==id && it.fluxo.ativo && it.revisao==rev } ?: run {
                runCatching { dbh.finalizarOcorrencia(id,rev,quando,false) }; continue
            }
            ServicoAgenda.iniciar(app,id,rev,quando)
            return  // um por vez: o servico e' fila unica
        }
    }
    @Synchronized fun replanejar(c:Context) {
        val app=c.applicationContext;val prefs=app.getSharedPreferences(PREF,Context.MODE_PRIVATE)
        val antigos=prefs.getStringSet("ids",emptySet())?.toSet().orEmpty()
        for(id in antigos) alarme(app).cancel(pendente(app,id))
        val ids=mutableSetOf<String>()
        if(permitido(app)) {
            val raw=JSONObject(ArmazenamentoFluxos.listar(app)).getJSONArray("fluxos")
            val configs=LeitorFluxos.lerComCache(app).associateBy { it.fluxo.id }
            for(i in 0 until raw.length()) {
                val f=raw.getJSONObject(i);if(!f.optBoolean("ativo"))continue
                val legado=f.optString("tipoGatilho")=="HORARIO"
                // Faixa sem "A cada": vale so' quando Inicio = Fim (um envio por dia).
                val faixaUmPorDia=f.optString("horarioInicio","")==f.optString("horarioFim","")&&f.optString("horarioInicio","").matches(Regex("[0-2][0-9]:[0-5][0-9]"))
                if(!legado && (!f.optBoolean("horarioAtivo",false)
                    || (f.optInt("intervaloFaixaMin",0) !in 1..1440 && !faixaUmPorDia))) continue
                val cfg=configs[f.getString("id")] ?: continue
                val quando=(if(legado) proxima(f,Instant.now(),ZoneId.systemDefault()) else proximaFaixa(f,Instant.now(),ZoneId.systemDefault())) ?: continue
                alarme(app).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,quando.toEpochMilli(),pendente(app,cfg.fluxo.id,cfg.revisao,quando.toEpochMilli()))
                ids.add(cfg.fluxo.id)
            }
        }
        check(prefs.edit().putStringSet("ids",ids).commit())
    }
    internal fun valido(c:Context,id:String,rev:String,quando:Long,agora:Long):LeitorFluxos.Config? {
        if(quando<=0 || agora<quando || agora-quando>5*60_000L) return null
        val cfg=LeitorFluxos.lerComCache(c).firstOrNull { it.fluxo.id==id && it.fluxo.ativo && it.textoSomente() && it.revisao==rev && (it.fluxo.tipoGatilho==MotorFluxo.TipoEvento.HORARIO || (it.horarioAtivo && (it.intervaloFaixaMin in 1..1440 || it.inicio==it.fim))) } ?: return null
        val arr=JSONObject(ArmazenamentoFluxos.listar(c)).getJSONArray("fluxos")
        val f=(0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { it.getString("id")==id } ?: return null
        val antes=Instant.ofEpochMilli(quando-1)
        val expected=(if(f.optString("tipoGatilho")=="HORARIO") proxima(f,antes,ZoneId.systemDefault()) else proximaFaixa(f,antes,ZoneId.systemDefault()))?.toEpochMilli()
        return if(expected==quando && cfg.horarioPermite(quando)) cfg else null
    }
}

class AlarmePerfilReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val id=intent.getStringExtra("id") ?: return;val rev=intent.getStringExtra("rev") ?: return;val quando=intent.getLongExtra("quando",0)
        val pending=goAsync();val worker=Executors.newSingleThreadExecutor();worker.execute {
            try { runCatching {
                val cfg=AgendaAndroid.valido(context,id,rev,quando,System.currentTimeMillis())
                AgendaAndroid.replanejar(context)
                if(cfg!=null) ServicoAgenda.iniciar(context,id,rev,quando)
            } } finally { pending.finish();worker.shutdown() }
        }
    }
}
class ReinicioAgendaReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))return
        val subir = intent.action in setOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED)
        val pending=goAsync();val worker=Executors.newSingleThreadExecutor();worker.execute {
            try {
                runCatching { AgendaAndroid.replanejar(context) }
                runCatching { AgendaAndroid.retomarPendentes(context) }
                // Depois de reiniciar o aparelho, retoma a API se ela estava ligada quando o
                // aparelho desligou. O que o usuário desligou na tela (wca_pausado) continua desligado.
                if (subir && context.getSharedPreferences("api_local",Context.MODE_PRIVATE).getBoolean("wca_ligado",false)) {
                    runCatching { ServicoApi.iniciar(context) }
                }
            } finally { pending.finish();worker.shutdown() }
        }
    }
}
