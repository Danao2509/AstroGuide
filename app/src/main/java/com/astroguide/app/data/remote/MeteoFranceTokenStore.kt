package com.astroguide.app.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object MeteoFranceTokenStore {
 private const val PREFS="astroguide_secure"
 private const val VALUE="mf_token"
 private const val ALIAS="astroguide_meteofrance_key"
 private fun key():SecretKey {
  val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  (ks.getKey(ALIAS,null) as? SecretKey)?.let{return it}
  val gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
  gen.init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
  return gen.generateKey()
 }
 fun save(context:Context,token:String){
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key())
  val encrypted=c.doFinal(token.toByteArray(Charsets.UTF_8))
  val packed=c.iv+encrypted
  context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(VALUE,Base64.encodeToString(packed,Base64.NO_WRAP)).apply()
 }
 fun read(context:Context):String?=runCatching{
  val packed=Base64.decode(context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(VALUE,null),Base64.NO_WRAP)
  val iv=packed.copyOfRange(0,12);val data=packed.copyOfRange(12,packed.size)
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv))
  String(c.doFinal(data),Charsets.UTF_8)
 }.getOrNull()
 fun clear(context:Context){context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().remove(VALUE).apply()}
}