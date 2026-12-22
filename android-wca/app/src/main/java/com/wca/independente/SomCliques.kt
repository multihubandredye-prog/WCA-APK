package com.wca.independente

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window

/**
 * Toque de clique dos botoes (18/12). Os sons vem das midias baixadas
 * (`resources/media/audio`); o padrao de fabrica e' `click-sound.mp3` e a
 * escolha + o silenciador ficam nas Configuracoes do aplicativo.
 *
 * O gancho e' o `dispatchTouchEvent` das janelas: o som toca quando um toque
 * termina em cima de um elemento clicavel de verdade -- nada de clique fantasma
 * no fundo.
 */
object SomCliques {
    private const val PADRAO = "button-ui.mp3"
    private var pool: SoundPool? = null
    private var somId = 0
    private var carregadoDe = ""
    @Volatile private var pronto = false

    private fun prefs(context: Context) = context.getSharedPreferences("wca_sons", Context.MODE_PRIVATE)
    fun ligado(context: Context): Boolean = prefs(context).getBoolean("clique", true)
    fun definirLigado(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("clique", on).apply()
    }
    fun somEscolhido(context: Context): String = prefs(context).getString("som", PADRAO) ?: PADRAO
    fun definirSom(context: Context, nameText: String) {
        prefs(context).edit().putString("som", nameText).apply()
        carregadoDe = ""
    }

    /** Deixa o som escolhido carregado para o primeiro clique ja' soar. */
    fun preparar(context: Context) = runCatching { load(context, false) }

    /** Toca o som escolhido, se houver e estiver ligado. Nunca trava. */
    fun tocar(context: Context) {
        if (!ligado(context)) return
        runCatching { load(context, true) }
    }

    private fun load(context: Context, tocarAgora: Boolean) {
        val nameText = somEscolhido(context)
        val f = MidiasWca.file(context, "audio/" + nameText) ?: return
        synchronized(this) {
            if (pool == null) {
                pool = SoundPool.Builder().setMaxStreams(2)
                    .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .build()
            }
            if (carregadoDe != f.absolutePath) {
                pronto = false; carregadoDe = f.absolutePath
                pool?.setOnLoadCompleteListener { _, _, _ -> pronto = true }
                somId = pool?.load(f.absolutePath, 1) ?: 0
            }
            if (tocarAgora && pronto && somId != 0) pool?.play(somId, 0.9f, 0.9f, 1, 0, 1f)
        }
    }

    private var toqueX = 0f
    private var toqueY = 0f
    private var arrastou = false

    /**
     * Chamado do `dispatchTouchEvent` da janela: toca quando o toque termina em
     * cima de um elemento clicavel (botao, aba, item de lista...) E sem o dedo
     * ter arrastado -- rolar o menu ou a ajuda e' arrastar, e nao e' clique
     * (19/12: o som disparava sozinho ao rolar as telas).
     */
    fun naJanela(context: Context, janela: Window?, ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { toqueX = ev.rawX; toqueY = ev.rawY; arrastou = false }
            MotionEvent.ACTION_MOVE -> {
                if (!arrastou) {
                    val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
                    if (Math.abs(ev.rawX - toqueX) > slop || Math.abs(ev.rawY - toqueY) > slop) arrastou = true
                }
            }
            MotionEvent.ACTION_UP -> {
                if (arrastou || !ligado(context)) return
                runCatching {
                    val root = janela?.decorView ?: return
                    if (emClicavel(root, ev.rawX.toInt(), ev.rawY.toInt())) tocar(context)
                }
            }
            MotionEvent.ACTION_CANCEL -> arrastou = false
        }
    }

    private fun emClicavel(v: View, x: Int, y: Int): Boolean {
        if (v.visibility != View.VISIBLE) return false
        val loc = IntArray(2); v.getLocationOnScreen(loc)
        val dentro = x >= loc[0] && x < loc[0] + v.width && y >= loc[1] && y < loc[1] + v.height
        if (!dentro) return false
        if (v is ViewGroup) {
            for (i in v.childCount - 1 downTo 0) if (emClicavel(v.getChildAt(i), x, y)) return true
        }
        return v.isClickable || v.isLongClickable
    }
}
