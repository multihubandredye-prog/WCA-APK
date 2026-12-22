package com.wca.independente.tarefas

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Diário privado: uma ação marcada como iniciada nunca é repetida após resultado incerto. */
class BancoTarefas(c: Context): SQLiteOpenHelper(c.applicationContext,"atendimentos-wca.db",null,7) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE eventos (conta TEXT NOT NULL, conversa TEXT NOT NULL, autor TEXT NOT NULL, evento TEXT NOT NULL, recebido INTEGER NOT NULL, PRIMARY KEY(conta,conversa,autor,evento))")
        criarEnviadas(db)
        criarReservas(db)
        criarOcorrencias(db)
        criarAtividade(db)
        criarEnviosPerfil(db)
        criarOcorrenciasFeitas(db)
        db.execSQL("CREATE TABLE sessoes (conta TEXT NOT NULL, conversa TEXT NOT NULL, autor TEXT NOT NULL, fluxo TEXT NOT NULL, revisao TEXT NOT NULL, etapa TEXT NOT NULL, enquete TEXT NOT NULL, estado TEXT NOT NULL, atualizado INTEGER NOT NULL, PRIMARY KEY(conta,conversa,autor))")
    }
    private fun criarEnviadas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE enviadas (conta TEXT NOT NULL, conversa TEXT NOT NULL, mensagem TEXT NOT NULL, criado INTEGER NOT NULL, PRIMARY KEY(conta,conversa,mensagem))")
    }
    private fun criarReservas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE reservas_envio (conta TEXT NOT NULL, conversa TEXT NOT NULL, criado INTEGER NOT NULL, PRIMARY KEY(conta,conversa))")
    }
    private fun criarOcorrencias(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE agenda_ocorrencias (perfil TEXT NOT NULL, revisao TEXT NOT NULL, instante INTEGER NOT NULL, estado TEXT NOT NULL, criado INTEGER NOT NULL, PRIMARY KEY(perfil,revisao,instante))")
    }
    /**
     * Destinos ja' concluidos numa ocorrencia agendada.
     *
     * O envio de uma ocorrencia pode passar de uma centena de mensagens (10 grupos
     * x 6 imagens). Se o processo morrer no meio, sem esta tabela a ocorrencia
     * ficava BLOQUEADA (nem repetia, nem terminava) ou era refeita por inteiro,
     * duplicando o que ja' tinha saido. Com ela, a retomada continua de onde parou.
     */
    private fun criarOcorrenciasFeitas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE agenda_feitas (perfil TEXT NOT NULL, revisao TEXT NOT NULL, instante INTEGER NOT NULL, posicao INTEGER NOT NULL, destino TEXT NOT NULL, mensagem TEXT NOT NULL, PRIMARY KEY(perfil,revisao,instante,posicao,destino))")
    }
    private fun criarAtividade(db: SQLiteDatabase) { db.execSQL("CREATE TABLE atividade_conversas (conta TEXT NOT NULL, conversa TEXT NOT NULL, instante INTEGER NOT NULL, PRIMARY KEY(conta,conversa))") }
    /** Ultimo identificador enviado pelo proprio perfil em cada conversa; usado pela tarefa de apagar. */
    private fun criarEnviosPerfil(db: SQLiteDatabase) { db.execSQL("CREATE TABLE envios_perfil (conta TEXT NOT NULL, conversa TEXT NOT NULL, fluxo TEXT NOT NULL, mensagem TEXT NOT NULL, criado INTEGER NOT NULL, PRIMARY KEY(conta,conversa,fluxo))") }
    fun registrarAtividade(db: SQLiteDatabase,e: MotorFluxo.Evento): Long? {
        val anterior=db.rawQuery("SELECT instante FROM atividade_conversas WHERE account=? AND conversa=?",arrayOf(e.account,e.conversa)).use { if(it.moveToFirst()) it.getLong(0) else null }
        if(anterior==null || e.instante>anterior) { val v=ContentValues().apply { put("account",e.account);put("conversa",e.conversa);put("instante",e.instante) }; check(db.insertWithOnConflict("atividade_conversas",null,v,SQLiteDatabase.CONFLICT_REPLACE)!=-1L) }
        return anterior
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        require(oldVersion in 1..6 && newVersion == 7) { "Migração não suportada; dados preservados." }
        if (oldVersion == 1) criarEnviadas(db)
        if (oldVersion <= 2) criarReservas(db)
        if (oldVersion <= 3) criarOcorrencias(db)
        if (oldVersion <= 4) criarAtividade(db)
        if (oldVersion <= 5) criarEnviosPerfil(db)
        if (oldVersion <= 6) criarOcorrenciasFeitas(db)
    }
    /** Guarda o ultimo envio confirmado do perfil para que uma exclusao posterior saiba o alvo. */
    fun guardarEnvioPerfil(db: SQLiteDatabase,account:String,conversa:String,fluxo:String,mensagem:String) {
        if (fluxo.isBlank() || mensagem.isBlank()) return
        val v=ContentValues().apply { put("account",account);put("conversa",conversa);put("fluxo",fluxo);put("mensagem",mensagem);put("criado",System.currentTimeMillis()) }
        db.insertWithOnConflict("envios_perfil",null,v,SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun ultimoEnvioPerfil(db: SQLiteDatabase,account:String,conversa:String,fluxo:String): String? =
        db.rawQuery("SELECT mensagem FROM envios_perfil WHERE account=? AND conversa=? AND fluxo=?",arrayOf(account,conversa,fluxo)).use { if(it.moveToFirst()) it.getString(0) else null }
    /** Reserva durável anterior a qualquer envio; duplicatas ou retomadas incertas não são executadas. */
    fun reservarOcorrencia(perfil: String, revisao: String, instante: Long): Boolean {
        require(perfil.isNotBlank() && revisao.isNotBlank() && instante>0) { "Falta o perfil ou a revisão para gravar a tarefa." }
        val values=ContentValues().apply { put("perfil",perfil);put("revisao",revisao);put("instante",instante);put("state","EXECUTANDO");put("criado",System.currentTimeMillis()) }
        // CONFLICT_IGNORE mantem a ocorrencia quando ela ja' existe: e' o que impede
        // duas execucoes no mesmo instante. A retomada (processo morto) e' tratada
        // pelo estado EXECUTANDO em ocorrenciasPendentes().
        return writableDatabase.insertWithOnConflict("agenda_ocorrencias",null,values,SQLiteDatabase.CONFLICT_IGNORE)!=-1L
    }
    fun finalizarOcorrencia(perfil: String, revisao: String, instante: Long, sucesso: Boolean) {
        val values=ContentValues().apply { put("state",if(sucesso) "CONCLUIDO" else "BLOQUEADO") }
        check(writableDatabase.update("agenda_ocorrencias",values,"perfil=? AND revisao=? AND instante=? AND state='EXECUTANDO'",arrayOf(perfil,revisao,instante.toString()))==1)
    }
    /** Posicoes ja' concluidas desta ocorrencia, no formato "posicao|destino". */
    fun destinosFeitos(perfil: String, revisao: String, instante: Long): Set<String> {
        val saida=HashSet<String>()
        readableDatabase.rawQuery("SELECT position,target FROM agenda_feitas WHERE perfil=? AND revisao=? AND instante=?",
            arrayOf(perfil,revisao,instante.toString())).use { c ->
            while(c.moveToNext()) saida.add(c.getInt(0).toString()+"|"+c.getString(1))
        }
        return saida
    }
    fun marcarDestinoFeito(perfil: String, revisao: String, instante: Long, position: Int, target: String, mensagem: String) {
        val v=ContentValues().apply { put("perfil",perfil);put("revisao",revisao);put("instante",instante)
            put("position",position);put("target",target);put("mensagem",mensagem) }
        check(writableDatabase.insertWithOnConflict("agenda_feitas",null,v,SQLiteDatabase.CONFLICT_REPLACE)!=-1L) { "Progresso da agenda não gravado." }
    }
    /** Ocorrencias que comecaram e nao terminaram (o processo morreu no meio). */
    fun ocorrenciasPendentes(): List<Triple<String,String,Long>> {
        val saida=ArrayList<Triple<String,String,Long>>()
        readableDatabase.rawQuery("SELECT perfil,revisao,instante FROM agenda_ocorrencias WHERE state='EXECUTANDO'",null).use { c ->
            while(c.moveToNext()) saida.add(Triple(c.getString(0),c.getString(1),c.getLong(2)))
        }
        return saida
    }
    fun estadoOcorrencia(perfil: String, revisao: String, instante: Long): String? {
        return readableDatabase.rawQuery("SELECT state FROM agenda_ocorrencias WHERE perfil=? AND revisao=? AND instante=?",arrayOf(perfil,revisao,instante.toString())).use { if(it.moveToFirst()) it.getString(0) else null }
    }
    /**
     * A reserva é persistida ANTES do envio. Resultado incerto bloqueia novos
     * envios próprios nesse chat por [VALIDADE_RESERVA_MS].
     *
     * Sem a validade, uma reserva órfã (app morto entre a reserva e a
     * confirmação) travava o destino para sempre: todo envio seguinte falhava
     * com "Envio anterior neste destino sem confirmação" e, num perfil de
     * vários grupos, os grupos seguintes nunca recebiam. Passado o prazo a
     * reserva é descartada e o envio pode ser tentado de novo.
     */
    fun reservarEnvio(db: SQLiteDatabase, account: String, conversa: String) {
        val now=System.currentTimeMillis()
        db.delete("reservas_envio","criado < ?",arrayOf((now-VALIDADE_RESERVA_MS).toString()))
        val v=ContentValues().apply { put("account",account);put("conversa",conversa);put("criado",now) }
        check(db.insertWithOnConflict("reservas_envio",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1L) { "Envio anterior neste destino sem confirmação." }
    }
    companion object {
        /** Uma reserva vive o suficiente para um envio lento, e não mais que isso. */
        internal const val VALIDADE_RESERVA_MS = 10*60_000L
    }
    /** Solta a reserva de um envio que a API recusou (nao houve mensagem). */
    fun liberarReserva(db: SQLiteDatabase, account: String, conversa: String) {
        db.delete("reservas_envio","account=? AND conversa=?",arrayOf(account,conversa))
    }
    fun confirmarEnvio(db: SQLiteDatabase, account: String, conversa: String, id: String) {
        require(id.isNotBlank()) { "Envio sem identificador confirmado." }
        db.beginTransaction()
        try {
            val v=ContentValues().apply { put("account",account);put("conversa",conversa);put("mensagem",id);put("criado",System.currentTimeMillis()) }
            check(db.insertWithOnConflict("enviadas",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1L) { "Identificador de envio repetido." }
            check(db.delete("reservas_envio","account=? AND conversa=?",arrayOf(account,conversa))==1)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun guardarEnviada(db: SQLiteDatabase,e: MotorFluxo.Evento,id: String) {
        require(id.isNotBlank()) { "Envio sem identificador confirmado." }
        val v=ContentValues().apply { put("account",e.account);put("conversa",e.conversa);put("mensagem",id);put("criado",System.currentTimeMillis()) }
        check(db.insertWithOnConflict("enviadas",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1L) { "Identificador de envio repetido." }
    }
    fun motivoEco(db: SQLiteDatabase,e: MotorFluxo.Evento): String? {
        db.rawQuery("SELECT 1 FROM enviadas WHERE account=? AND mensagem=?",arrayOf(e.account,e.id)).use { if(it.moveToFirst())return "ECO_CONHECIDO" }
        // So' a reserva desta conversa conta: antes qualquer reserva pendente da
        // conta (outro grupo, outro perfil) fazia todo evento enviado por mim cair
        // em RESERVA_PENDENTE e o perfil parava sem explicacao.
        db.rawQuery("SELECT 1 FROM reservas_envio WHERE account=? AND conversa=? AND criado>=?",
            arrayOf(e.account,e.conversa,(System.currentTimeMillis()-VALIDADE_RESERVA_MS).toString())).use { if(it.moveToFirst())return "RESERVA_PENDENTE" }
        return null
    }
    fun ehEnviada(db: SQLiteDatabase,e: MotorFluxo.Evento): Boolean = motivoEco(db,e)!=null
    data class Sessao(val fluxo: String,val revisao: String,val step: String,val enquete: String,val state: String,val atualizado: Long)
    fun sessao(db: SQLiteDatabase,e: MotorFluxo.Evento): Sessao? {
        db.rawQuery("SELECT fluxo,revisao,step,enquete,state,atualizado FROM sessoes WHERE account=? AND conversa=? AND autor=?", arrayOf(e.account,e.conversa,e.remetente)).use { c ->
            return if(c.moveToFirst()) Sessao(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5)) else null
        }
    }
    fun registrarEvento(db: SQLiteDatabase,e: MotorFluxo.Evento,now: Long): Boolean {
        val v=ContentValues().apply { put("account",e.account);put("conversa",e.conversa);put("autor",e.remetente);put("evento",e.id);put("recebido",now) }
        return db.insertWithOnConflict("eventos",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1L
    }
    fun save(db: SQLiteDatabase,e: MotorFluxo.Evento,fluxo: String,revisao: String,step: String,enquete: String,state: String) {
        val v=ContentValues().apply { put("account",e.account);put("conversa",e.conversa);put("autor",e.remetente);put("fluxo",fluxo);put("revisao",revisao);put("step",step);put("enquete",enquete);put("state",state);put("atualizado",System.currentTimeMillis()) }
        db.insertWithOnConflict("sessoes",null,v,SQLiteDatabase.CONFLICT_REPLACE).also { check(it!=-1L) }
    }
    fun remove(db: SQLiteDatabase,e: MotorFluxo.Evento) { db.delete("sessoes","account=? AND conversa=? AND autor=?",arrayOf(e.account,e.conversa,e.remetente)) }
    fun recuperarInterrompidos() {
        val db=writableDatabase;db.beginTransaction()
        try { db.execSQL("UPDATE sessoes SET state='BLOQUEADO' WHERE state='EXECUTANDO'");db.execSQL("UPDATE agenda_ocorrencias SET state='BLOQUEADO' WHERE state='EXECUTANDO'");db.setTransactionSuccessful() } finally { db.endTransaction() }
    }
    fun bloquear(e: MotorFluxo.Evento) { writableDatabase.execSQL("UPDATE sessoes SET state='BLOQUEADO', atualizado=? WHERE account=? AND conversa=? AND autor=?", arrayOf(System.currentTimeMillis(),e.account,e.conversa,e.remetente)) }
    fun totalBloqueadas(): Long = android.database.DatabaseUtils.longForQuery(readableDatabase,"SELECT count(*) FROM sessoes WHERE state='BLOQUEADO'",null)
    /** Exclusivamente sob confirmação do usuário; não afeta eventos, histórico ou mensagens. */
    fun zerarSessoes() { writableDatabase.delete("sessoes",null,null) }
}
