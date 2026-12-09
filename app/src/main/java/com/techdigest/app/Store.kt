package com.techdigest.app

import android.content.*
import android.database.sqlite.*
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.*

class Store(val ctx:Context):SQLiteOpenHelper(ctx,"digest_nullnull.db",null,1) {
    val prefs=ctx.getSharedPreferences("settings_nullnull",Context.MODE_PRIVATE)
    fun rooms()=listOf(Core.SOURCE_ROOM)
    fun status(s:String) { prefs.edit().putString("status", "${Core.stamp(System.currentTimeMillis())} · $s").apply() }
    override fun onCreate(db:SQLiteDatabase) { db.execSQL("CREATE TABLE messages(id TEXT PRIMARY KEY,room TEXT NOT NULL,at INTEGER NOT NULL,sender TEXT NOT NULL,body TEXT NOT NULL)"); db.execSQL("CREATE INDEX message_time ON messages(at)"); db.execSQL("CREATE TABLE issues(id TEXT PRIMARY KEY,kind TEXT NOT NULL,cutoff INTEGER NOT NULL,body TEXT NOT NULL)") }
    override fun onUpgrade(db:SQLiteDatabase,o:Int,n:Int) { error("Unsupported migration") }
    fun insert(messages:List<Core.Message>):Int { val db=writableDatabase; var count=0; db.beginTransaction(); try { for(m in messages){ if(!Core.isAllowedRoom(m.room)) continue; val v=ContentValues().apply{put("id",m.id);put("room",m.room);put("at",m.at);put("sender",m.sender);put("body",m.body)}; if(db.insertWithOnConflict("messages",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1L)count++ };db.setTransactionSuccessful() }finally{db.endTransaction()};return count }
    fun messages(from:Long,to:Long):List<Core.Message> { val allowed=rooms().toSet(); val out=mutableListOf<Core.Message>(); readableDatabase.rawQuery("SELECT id,room,at,sender,body FROM messages WHERE at>? AND at<=? ORDER BY at,id",arrayOf(from.toString(),to.toString())).use{while(it.moveToNext()) if(it.getString(1) in allowed)out+=Core.Message(it.getString(0),it.getString(1),it.getLong(2),it.getString(3),it.getString(4))};return out }
    fun message(id:String):Core.Message?=readableDatabase.rawQuery("SELECT id,room,at,sender,body FROM messages WHERE id=?",arrayOf(id)).use{if(it.moveToFirst() && it.getString(1) in rooms())Core.Message(it.getString(0),it.getString(1),it.getLong(2),it.getString(3),it.getString(4)) else null}
    data class Issue(val id:String,val kind:String,val cutoff:Long,val body:JSONObject)
    fun issues(kind:String?=null,from:Long=0,to:Long=Long.MAX_VALUE):List<Issue> {val out=mutableListOf<Issue>();val sql="SELECT id,kind,cutoff,body FROM issues WHERE cutoff>? AND cutoff<=?"+(if(kind!=null)" AND kind=?" else "")+" ORDER BY cutoff DESC";val args=mutableListOf(from.toString(),to.toString());if(kind!=null)args+=kind;readableDatabase.rawQuery(sql,args.toTypedArray()).use{while(it.moveToNext())out+=Issue(it.getString(0),it.getString(1),it.getLong(2),JSONObject(it.getString(3)))};return out}
    fun save(kind:String,cutoff:Long,body:JSONObject){writableDatabase.insertWithOnConflict("issues",null,ContentValues().apply{put("id","$kind-$cutoff");put("kind",kind);put("cutoff",cutoff);put("body",body.toString())},SQLiteDatabase.CONFLICT_IGNORE)}
    fun clearAll(){writableDatabase.delete("messages",null,null);writableDatabase.delete("issues",null,null)}
    private fun key():SecretKey { val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}; val alias="digest.api.key"; if(ks.containsAlias(alias)) return ks.getKey(alias,null) as SecretKey;return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())}.generateKey() }
    fun setSecret(s:String){val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());prefs.edit().putString("secret",Base64.encodeToString(c.iv+c.doFinal(s.toByteArray()),Base64.NO_WRAP)).apply()}
    fun secret():String {val v=prefs.getString("secret",null)?:return "";val raw=Base64.decode(v,Base64.NO_WRAP);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,raw.copyOfRange(0,12)));return c.doFinal(raw.copyOfRange(12,raw.size)).decodeToString()}
}
