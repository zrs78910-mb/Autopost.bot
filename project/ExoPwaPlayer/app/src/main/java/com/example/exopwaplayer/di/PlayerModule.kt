package com.example.exopwaplayer.di

import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.exopwaplayer.player.PlayerService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PlayerModule {

    @Provides
    @Singleton
    fun provideMediaControllerFuture(@ApplicationContext context: Context): ListenableFuture<MediaController> {
        val sessionToken = SessionToken(context, android.content.ComponentName(context, PlayerService::class.java))
        return MediaController.Builder(context, sessionToken).buildAsync()
    }

    @Provides
    @Singleton
    fun provideMediaController(controllerFuture: ListenableFuture<MediaController>): MediaController {
        // Blocking call to get the controller, which is acceptable for a Singleton dependency
        // that is only used after the service is started.
        return controllerFuture.get()
    }
}
