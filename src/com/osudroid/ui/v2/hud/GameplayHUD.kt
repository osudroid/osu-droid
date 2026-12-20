package com.osudroid.ui.v2.hud

import android.graphics.PointF
import com.osudroid.resources.R.string
import com.osudroid.ui.v2.hud.elements.HUDAccuracyCounter
import com.osudroid.ui.v2.hud.elements.HUDPieSongProgress
import com.osudroid.ui.v2.hud.elements.HUDScoreCounter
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
import com.reco1l.framework.forEachTolerant
import com.osudroid.ui.v2.hud.editor.HUDElementSelector
import com.reco1l.osu.ui.MessageDialog
import com.osudroid.utils.updateThread
import com.osudroid.beatmaps.constants.HitObjectType
import com.osudroid.beatmaps.hitobjects.HitObject
import org.anddev.andengine.entity.IEntity
import org.anddev.andengine.input.touch.TouchEvent
import org.json.JSONObject
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.ToastLogger
import ru.nsu.ccfit.zuev.osu.game.GameScene
import ru.nsu.ccfit.zuev.osu.scoring.*
import ru.nsu.ccfit.zuev.skins.OsuSkin
import ru.nsu.ccfit.zuev.skins.SkinJsonReader
import java.io.File
import kotlin.reflect.full.primaryConstructor
import ru.nsu.ccfit.zuev.osu.helper.StringTable
import kotlin.reflect.*

class GameplayHUD : Container(), IGameplayEvents {

    /**
     * The currently selected element.
     */
    var selected: HUDElement? = null
        set(value) {
            if (field != value) {
                field = value
                forEachElement { it.onSelectionStateChange(it == value) }

                // Move to front
                if (value != null) {
                    setChildIndex(value, mChildren.size - 1)

                    // Preserve overlay on top of the element.
                    if (value.editorOverlay != null) {
                        setChildIndex(value.editorOverlay, mChildren.size - 1)
                    }

                    elementSelector?.collapse()
                }
            }
        }

    /**
     * The element selector used in edit mode.
     */
    var elementSelector: HUDElementSelector? = null
        private set


    private var isInEditMode = false


    init {
        width = fill()
        height = fill()
    }


    override fun onManagedUpdate(deltaTimeSec: Float) {
        if (UIEngine.current.scene != GlobalManager.getInstance().gameScene?.scene) {
            // Detach on the next tick to ensure that parent's entity list stays stable throughout this tick.
            updateThread { removeSelf() }
            return
        }

        super.onManagedUpdate(deltaTimeSec)
    }


    /**
     * Checks if the HUD has an element of the specified type.
     */
    fun hasElement(type: KClass<out HUDElement>): Boolean {
        return mChildren?.any { type.isInstance(it) } ?: false
    }

    /**
     * Adds an element to the HUD.
     */
    fun addElement(data: HUDElementSkinData, inEditMode: Boolean = isInEditMode) {
        val element = data.type.primaryConstructor!!.call()

        // In edit mode, all elements should be shown.
        if (!inEditMode && !element.shouldBeShown) {
            return
        }

        +(element)
        element.restoreData = data
        element.setSkinData(data)
        element.setEditMode(inEditMode)
    }

    /**
     * Called when the back button is pressed.
     */
    fun onBackPress() {

        if (elementSelector?.isExpanded == true) {
            elementSelector?.collapse()
            return
        }

        MessageDialog()
            .setTitle(StringTable.get(string.hudEditor_modal_title))
            .addButton(StringTable.get(string.hudEditor_modal_save)) {
                it.dismiss()
                updateThread {
                    ToastLogger.showText(string.hudEditor_saving, true)
                    setEditMode(false)
                    saveToSkinJSON()
                    ToastLogger.showText(string.hudEditor_saved, true)
                }
            }
            .addButton(StringTable.get(string.hudEditor_modal_discard)) {
                it.dismiss()
                updateThread {
                    setSkinData(OsuSkin.get().hudSkinData)
                    ToastLogger.showText(string.hudEditor_discarded, true)
                }
            }
            .addButton(StringTable.get(string.hudEditor_modal_reset)) {
                it.dismiss()
                updateThread {
                    setSkinData(HUDSkinData.Default)
                    ToastLogger.showText(string.hudEditor_reset, true)
                }
            }
            .addButton(StringTable.get(string.hudEditor_modal_cancel)) { it.dismiss() }
            .show()
    }


    //region Skinning

    /**
     * Saves the current HUD layout to the skin JSON file.
     */
    fun saveToSkinJSON() {

        val data = getSkinData()

        val jsonFile = File(Config.getSkinPath(), "skin.json")
        val json: JSONObject

        if (jsonFile.exists()) {
            json = JSONObject(jsonFile.reader().readText())
        } else {
            jsonFile.createNewFile()

            // We use the current skin data as a base to avoid losing any other skin data.
            json = SkinJsonReader.getReader().currentData
        }

        json.put("HUD", HUDSkinData.writeToJSON(data))
        jsonFile.writeText(json.toString(4))

        SkinJsonReader.getReader().currentData = json
        OsuSkin.get().hudSkinData = data
    }

    /**
     * Obtains the skin data of the HUD.
     */
    fun getSkinData(): HUDSkinData {
        return HUDSkinData(
            elements = mChildren?.filterIsInstance<HUDElement>()
                ?.map { it.getSkinData() }
                ?: emptyList()
        )
    }

    /**
     * Sets the skin data of the HUD.
     */
    fun setSkinData(layoutData: HUDSkinData) {
        selected = null
        mChildren?.filterIsInstance<HUDElement>()?.forEach(IEntity::detachSelf)

        // First pass: We attach everything so that elements can reference between them when
        // applying default layout.
        layoutData.elements.forEach { data -> addElement(data) }

        if (layoutData == HUDSkinData.Default) {
            applyDefaultLayout()
        }
    }

    private inline fun <reified T : HUDElement>getFirstOf() : T? {
        return mChildren?.firstOrNull { it is T } as? T
    }

    private fun applyDefaultLayout() {
        // The default layout is hardcoded to keep the original layout before the HUD editor was
        // implemented, as it used cross-references between elements that are not possible to be
        // set in the editor.
        val scoreCounter = getFirstOf<HUDScoreCounter>()
        val accuracyCounter = getFirstOf<HUDAccuracyCounter>()
        val pieSongProgress = getFirstOf<HUDPieSongProgress>()

        accuracyCounter?.y += (scoreCounter?.y ?: 0f) + (scoreCounter?.height ?: 0f)

        pieSongProgress?.y = (accuracyCounter?.y ?: 0f) + (accuracyCounter?.transformedHeight ?: 0f) / 2f
        pieSongProgress?.x = (accuracyCounter?.x ?: 0f) - (accuracyCounter?.transformedWidth ?: 0f) - 18f

        accuracyCounter?.restoreData = accuracyCounter.getSkinData()
        pieSongProgress?.restoreData = pieSongProgress.getSkinData()
    }

    //endregion

    //region Elements events

    private fun loadEditModeAssets() {
        ResourceManager.getInstance().loadHighQualityAsset("delete", "delete.png")
        ResourceManager.getInstance().loadHighQualityAsset("restore", "restore.png")
    }

    /**
     * Sets the editor mode of the HUD.
     */
    fun setEditMode(value: Boolean) {
        isInEditMode = value
        GlobalManager.getInstance().gameScene.isHUDEditorMode = value

        if (value) {
            loadEditModeAssets()

            elementSelector = HUDElementSelector(this)
        } else {
            elementSelector?.removeSelf()
            elementSelector = null
        }


        // Cannot use forEachElement {} because we're modifying the list.
        mChildren?.filterIsInstance<HUDElement>()?.forEach { it.setEditMode(value) }
    }

    override fun onAttached() {
        if (isInEditMode) {
            UIEngine.current.overlay.plusAssign(elementSelector)
        }
        super.onAttached()
    }

    //endregion

    //region Gameplay Events

    /**
     * Iterates over all the elements in the HUD.
     *
     * Note: If you need to remove elements you have to copy the list temporarily
     * using another method such as `filterIsInstance<HUDElement>()`.
     */
    inline fun forEachElement(action: (HUDElement) -> Unit) {
        // `action` may reorder `mChildren` (e.g. selecting an  element moves it to front), which
        // would cause a `ConcurrentModificationException` if we used a regular `forEach`.
        // Inlined so that the per-frame callers below don't allocate a capturing lambda.
        elementChildren?.forEachTolerant { if (it is HUDElement) action(it) }
    }

    /**
     * Exposes [mChildren] to [forEachElement], since a public inline function cannot access protected members.
     */
    @PublishedApi
    internal val elementChildren: List<IEntity>?
        get() = mChildren

    override fun onGameplayUpdate(gameScene: GameScene, secondsElapsed: Float) {
        forEachElement { it.onGameplayUpdate(gameScene, secondsElapsed) }
        elementSelector?.onGameplayUpdate(gameScene, secondsElapsed)
    }

    override fun onGameplayTouchDown(time: Float) {
        forEachElement { it.onGameplayTouchDown(time) }
        elementSelector?.onGameplayTouchDown(time)
    }

    override fun onHitObjectLifetimeStart(obj: HitObject) {
        forEachElement { it.onHitObjectLifetimeStart(obj) }
        elementSelector?.onHitObjectLifetimeStart(obj)
    }

    override fun onNoteHit(statistics: StatisticV2) {
        forEachElement { it.onNoteHit(statistics) }
        elementSelector?.onNoteHit(statistics)
    }

    override fun onBreakStateChange(isBreak: Boolean) {
        forEachElement { it.onBreakStateChange(isBreak) }
        elementSelector?.onBreakStateChange(isBreak)
    }

    override fun onAccuracyRegister(type: HitObjectType, accuracy: Float) {
        forEachElement { it.onAccuracyRegister(type, accuracy) }
        elementSelector?.onAccuracyRegister(type, accuracy)
    }

    override fun onAimJudgement(objectPosition: PointF, cursorPosition: PointF, objectRadius: Float) {
        forEachElement { it.onAimJudgement(objectPosition, cursorPosition, objectRadius) }
        elementSelector?.onAimJudgement(objectPosition, cursorPosition, objectRadius)
    }

    override fun onSeek() {
        forEachElement { it.onSeek() }
        elementSelector?.onSeek()
    }

    //endregion

    override fun onAreaTouched(event: TouchEvent, localX: Float, localY: Float): Boolean {

        // Ignoring touches on the element selector area when expanded.
        if (elementSelector?.isExpanded == true && localX <= elementSelector!!.width) {
            return false
        }

        if (!super.onAreaTouched(event, localX, localY)) {
            if (event.isActionDown) {
                selected = null
            }
            return false
        }
        return true
    }
}


