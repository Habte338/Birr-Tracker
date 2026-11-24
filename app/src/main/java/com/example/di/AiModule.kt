package com.example.di

import android.content.Context
import com.example.core.ai.AiKeySecureStorage
import com.example.core.ai.AiProviderClient
import com.example.core.ai.AiRemoteGateway
import com.example.core.ai.DefaultAiRemoteGateway
import com.example.core.security.AndroidKeyStoreCipher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object AiModule {

  @Provides
  @Singleton
  fun provideAiOkHttpClient(): OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .build()

  @Provides
  @Singleton
  fun provideAiKeySecureStorage(
    @ApplicationContext context: Context,
  ): AiKeySecureStorage {
    val file = File(context.noBackupFilesDir, AiKeySecureStorage.KEY_FILE_NAME)
    return AiKeySecureStorage(
      encryptedFile = file,
      cipher = AndroidKeyStoreCipher(keyAlias = AiKeySecureStorage.AI_KEYS_ALIAS),
    )
  }

  @Provides
  @Singleton
  fun provideAiRemoteGateway(okHttpClient: OkHttpClient): AiRemoteGateway =
    DefaultAiRemoteGateway(okHttpClient)

  @Provides
  @Singleton
  fun provideAiProviderClient(
    keyStorage: AiKeySecureStorage,
    remoteGateway: AiRemoteGateway,
  ): AiProviderClient = AiProviderClient(keyStorage, remoteGateway)
}
