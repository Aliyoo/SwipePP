package com.example

import android.app.Application
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.FlipYearImageLoaders
import com.example.work.LibraryIndexingWorker

class FlipYearApplication : Application(), ImageLoaderFactory, Configuration.Provider {

    override fun onCreate() {
        super.onCreate()
        LibraryIndexingWorker.enqueuePeriodicMaintenance(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun newImageLoader(): ImageLoader {
        return FlipYearImageLoaders.getMediaImageLoader(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        FlipYearImageLoaders.onTrimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        FlipYearImageLoaders.clearMemoryCaches()
    }
}
