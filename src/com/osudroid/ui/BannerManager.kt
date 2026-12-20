package com.osudroid.ui

import android.content.Intent
import android.net.Uri
import android.util.Log
import com.reco1l.verktex.*
import com.reco1l.verktex.data.*
import com.reco1l.verktex.math.*
import com.reco1l.verktex.ui.*
import com.reco1l.verktex.ui.container.*
import com.reco1l.verktex.ui.shape.*
import com.reco1l.verktex.ui.text.*
import com.reco1l.verktex.ui.control.*
import com.reco1l.verktex.ui.form.*
import com.reco1l.verktex.graphics.*
import com.reco1l.verktex.texture.*
import com.reco1l.verktex.time.*
import com.reco1l.verktex.input.*
import com.osudroid.ui.*
import com.reco1l.framework.net.JsonArrayRequest
import com.reco1l.framework.net.WebRequest
import org.anddev.andengine.input.touch.TouchEvent
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.online.OnlineManager
import java.io.File

object BannerManager {

    private const val BANNER_DURATION = 10f // Seconds


    @JvmStatic
    fun loadBannerSprite(): BannerSprite? {

        val banners = mutableListOf<Banner>()

        try {

            val bannersFolder = File(Config.getCachePath(), "banners").apply {
                delete()
                mkdirs()
            }

            JsonArrayRequest(OnlineManager.endpoint + "game/banner.php").use { request ->
                request.execute()

                for (i in 0 until request.json.length()) {

                    try {
                        val banner = request.json.getJSONObject(i)

                        val url = banner.getString("Url")
                        val imageLink = banner.getString("ImageLink")

                        WebRequest(imageLink).use { imageRequest ->

                            val bannerFile = File(bannersFolder, "${i}.png")
                            bannerFile.createNewFile()

                            imageRequest.execute()
                            imageRequest.responseBody.byteStream().use { input ->
                                bannerFile.outputStream().use { output ->
                                    input.copyTo(output)
                                }
                            }

                            ResourceManager.getInstance().loadHighQualityFile("banner@${i}", bannerFile)
                        }

                        banners.add(Banner(url, ResourceManager.getInstance().getTexture("banner@${i}")))

                    } catch (e: Exception) {
                        Log.e("BannerManager", "Failed to get banner at index ${i}.", e)
                    }
                }
            }

        } catch (e: Exception) {
            Log.e("BannerManager", "Failed to get banners from server.", e)
        }

        if (banners.isEmpty()) {
            return null
        }

        return BannerSprite(banners)
    }


    data class Banner(
        val url: String,
        val image: Texture.Region,
    )

    class BannerSprite(private val banners: List<Banner>) : Sprite() {


        private var currentBannerIndex = 0

        private var elapsedTimeSinceLastChange = 0f


        init {
            textureRegion = banners[currentBannerIndex].image
            alpha = 0f
        }


        override fun onLoadComplete() {
            fadeIn(0.75f)
        }


        override fun onUpdate(clock: FrameClock) {


            val deltaTimeSec = clock.elapsedFrameTime
            if (banners.size > 1) {

                if (elapsedTimeSinceLastChange > BANNER_DURATION) {
                    elapsedTimeSinceLastChange %= BANNER_DURATION

                    currentBannerIndex++
                    currentBannerIndex %= banners.size

                    val banner = banners[currentBannerIndex]

                    fadeOut(0.5f).after {
                        textureRegion = banner.image
                        fadeIn(0.5f)
                    }
                }
                elapsedTimeSinceLastChange += deltaTimeSec
            }
            super.onUpdate(clock)
        }

        override fun onAreaTouched(event: TouchEvent, localX: Float, localY: Float): Boolean {

            elapsedTimeSinceLastChange = 0f

            if (event.isActionDown) {
                clearModifiers(ModifierType.ScaleXY)
                scaleTo(0.95f, 0.1f)
            }

            if (event.isActionUp || event.isActionCancel || event.isActionOutside) {
                clearModifiers(ModifierType.ScaleXY)
                scaleTo(1f, 0.1f)

                val banner = banners[currentBannerIndex]

                if (event.isActionUp && banner.url.isNotBlank()) {
                    val uri = Uri.parse(banner.url)
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                    GlobalManager.getInstance().mainActivity.startActivity(intent)
                }
            }
            return true
        }
    }

}