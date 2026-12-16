package com.wca.independente

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import java.util.concurrent.Executors

/** Bloqueia apenas validade vencida/cancelamento inequívoco; nunca apaga sessão. */
object ControleLicenca {
    private const val SEIS_HORAS = 6L * 60 * 60 * 1000
    private const val JOB = 30606
    private const val PREF = "controle_licenca"
    fun cancelarConfirmado(context: Context, phone: String) {
        check(context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("cancelado_phone", phone).commit())
    }
    fun limparCancelamento(context: Context, phone: String) {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (p.getString("cancelado_phone", "") == phone) check(p.edit().remove("cancelado_phone").commit())
    }
    fun motivo(context: Context): String? {
        val phone = RegistroDispositivos.telefonePrincipal(context)
        val cancelled = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("cancelado_phone", "").orEmpty()
        if (phone.isNotBlank() && cancelled == phone) return "Assinatura Premium cancelada. Renove para voltar a utilizar o WCA."
        val license = runCatching { LicencaLocal.atual(context) }.getOrNull() ?: return "Não foi possível verificar a licença local."
        if (license.expired) return if (license.tipo == "premium") "Assinatura Premium expirada. Renove para voltar a utilizar o WCA." else "Período de teste expirado. Ative o Premium para continuar."
        return null
    }
    /**
     * So' informa o estado da licenca: nao derruba mais a API.
     *
     * 16/12, 20:55. Derrubar o processo deixava a pessoa sem cadastrar o numero principal -- e e'
     * ele que identifica a licença no servidor de assinaturas, entao quem ficava sem renovacao era
     * justamente quem precisava renovar. O bloqueio de uso fica no ApiLocal.exigirLicenca, que e'
     * onde a acao acontece; o processo continuar no ar nao libera nada.
     */
    fun aplicar(context: Context): String? = motivo(context)
    fun agendar(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB) != null) return
        val job = JobInfo.Builder(JOB, ComponentName(context, MonitorLicencaJob::class.java))
            .setPeriodic(SEIS_HORAS).setPersisted(true).build()
        check(scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS) { "Não foi possível agendar a verificação da licença." }
    }
    @Synchronized fun verificarSeDevido(context: Context) {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis(); val last = prefs.getLong("ultima_tentativa", 0L)
        if (last > 0 && now >= last && now - last < SEIS_HORAS) { aplicar(context); return }
        if (RegistroDispositivos.telefonePrincipal(context).length !in 10..15) { aplicar(context); return }
        check(prefs.edit().putLong("ultima_tentativa", now).commit())
        runCatching { PremiumOnline.verificar(context) }
        aplicar(context)
    }
    fun registrarTentativa(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putLong("ultima_tentativa", System.currentTimeMillis()).apply()
    }
}

/** JobScheduler é periódico e persistente, mas o Android pode atrasá-lo por bateria/force-stop. */
class MonitorLicencaJob : JobService() {
    private val executor = Executors.newSingleThreadExecutor()
    override fun onStartJob(params: JobParameters): Boolean {
        executor.execute {
            try { ControleLicenca.verificarSeDevido(applicationContext) }
            finally { jobFinished(params, false) }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean = true
    override fun onDestroy() { executor.shutdown(); super.onDestroy() }
}
