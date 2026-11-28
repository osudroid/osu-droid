package com.osudroid.ui.v2.modmenu

import com.edlplan.framework.easing.Easing
import com.osudroid.GameMode
import com.osudroid.beatmaps.BeatmapCache
import com.osudroid.data.BeatmapInfo
import com.osudroid.data.DatabaseManager
import com.reco1l.andengine.*
import com.reco1l.andengine.component.UIComponent.Companion.MatchContent
import com.reco1l.andengine.component.UIComponent.Companion.FillParent
import com.reco1l.andengine.container.*
import com.reco1l.andengine.shape.*
import com.reco1l.andengine.sprite.*
import com.reco1l.andengine.ui.*
import com.reco1l.framework.*
import com.reco1l.framework.math.*
import com.osudroid.multiplayer.api.RoomAPI.setPlayerMods
import com.osudroid.multiplayer.api.RoomAPI.setRoomMods
import com.osudroid.multiplayer.api.data.RoomMods
import com.osudroid.multiplayer.Multiplayer
import com.osudroid.ui.v2.ModsIndicator
import com.osudroid.ui.v2.StarRatingBadge
import com.osudroid.ui.v2.songselect.SongSelect
import com.osudroid.utils.ModHashMap
import com.osudroid.utils.async
import com.osudroid.utils.updateThread
import com.reco1l.andengine.component.*
import com.reco1l.andengine.ui.UITextButton
import com.rian.framework.RollingFloatCounter
import com.osudroid.difficulty.BeatmapDifficultyCalculator.calculateDroidDifficulty
import com.osudroid.difficulty.BeatmapDifficultyCalculator.calculateStandardDifficulty
import com.osudroid.mods.*
import com.osudroid.scoring.ScoreMultiplierCalculator
import com.osudroid.utils.allModsInstances
import com.osudroid.utils.applyMods
import com.osudroid.utils.calculateRate
import java.io.IOException
import kotlinx.coroutines.*
import ru.nsu.ccfit.zuev.osu.*
import ru.nsu.ccfit.zuev.osu.DifficultyAlgorithm.*
import ru.nsu.ccfit.zuev.osu.helper.*
import java.util.LinkedList
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.reflect.KClass
import kotlin.reflect.full.createInstance

object ModMenu : UIScene() {


    /**
     * List of currently enabled mods.
     */
    val enabledMods = ModHashMap()

    /**
     * List of all mod sections.
     */
    val modSections = mutableListOf<ModMenuSection>()

    /**
     * List of all mod toggles.
     */
    val modToggles = mutableListOf<ModMenuToggle>()


    private val modChangeQueue = LinkedList<Mod>()
    private val modPresetsSection: ModMenuPresetsSection

    private val customizeButton: UITextButton
    private val customizationMenu: ModCustomizationMenu
    private val selectedModsIndicator: ModsIndicator
    private val searchInput: ModMenuSearchInput

    private val rankedBadge: UIBadge
    private val arBadge: StatisticsBadge
    private val odBadge: StatisticsBadge
    private val csBadge: StatisticsBadge
    private val hpBadge: StatisticsBadge
    private val bpmBadge: StatisticsBadge
    private val starRatingBadge: StarRatingBadge
    private val scoreMultiplierBadge: StatisticsBadge

    // Can be canceled outside the update thread.
    @Volatile
    private var calculationJob: Job? = null


    init {
        isBackgroundEnabled = false

        ResourceManager.getInstance().loadHighQualityAsset("back-arrow", "back-arrow.png")
        ResourceManager.getInstance().loadHighQualityAsset("tune", "tune.png")
        ResourceManager.getInstance().loadHighQualityAsset("backspace", "backspace.png")
        ResourceManager.getInstance().loadHighQualityAsset("search-small", "search-small.png")
        ResourceManager.getInstance().loadHighQualityAsset("settings", "settings.png")

        customizationMenu = ModCustomizationMenu()

        attachChild(UIFlexContainer().apply {
            width = FillParent
            height = FillParent
            direction = FlexDirection.Column
            justifyContent = JustifyContent.SpaceBetween
            background = UIBox().apply {
                applyTheme = {
                    color = it.accentColor * 0.1f
                    alpha = 0.9f
                }
            }

            +UIContainer().apply {
                width = FillParent
                height = MatchContent
                padding = Vec4(60f, 12f)

                +UILinearContainer().apply {
                    orientation = Orientation.Horizontal
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    spacing = 10f

                    +UITextButton().apply {
                        text = "Back"
                        leadingIcon = UISprite().apply {
                            textureRegion = ResourceManager.getInstance().getTexture("back-arrow")
                            width = 28f
                            height = 28f
                        }
                        onActionUp = {
                            ResourceManager.getInstance().getSound("click-short-confirm")?.play()
                            back()
                        }
                        onActionCancel = { ResourceManager.getInstance().getSound("click-short")?.play() }
                    }

                    customizeButton = UITextButton().apply {
                        text = "Customize"
                        isEnabled = false
                        leadingIcon = UISprite().apply {
                            textureRegion = ResourceManager.getInstance().getTexture("tune")
                            width = 28f
                            height = 28f
                        }
                        onActionUp = {
                            ResourceManager.getInstance().getSound("click-short-confirm")?.play()
                            if (customizationMenu.isVisible) {
                                customizationMenu.hide()
                            } else {
                                customizationMenu.show()
                            }
                        }
                        onActionCancel = { ResourceManager.getInstance().getSound("click-short")?.play() }
                    }

                    +customizeButton

                    +UITextButton().apply {
                        text = "Clear"
                        applyTheme = {}
                        color = Color4(0xFFFFBFBF)
                        background?.color = Color4(0xFF342121)
                        leadingIcon = UISprite().apply {
                            textureRegion = ResourceManager.getInstance().getTexture("backspace")
                            width = 28f
                            height = 28f
                        }
                        onActionUp = {
                            ResourceManager.getInstance().getSound("click-short-confirm")?.play()
                            clear()
                        }
                        onActionCancel = { ResourceManager.getInstance().getSound("click-short")?.play() }
                    }

                    +UIScrollableContainer().apply {
                        width = 340f
                        height = MatchContent
                        anchor = Anchor.CenterLeft
                        origin = Anchor.CenterLeft
                        scrollAxes = Axes.X
                        clipToBounds = true

                        selectedModsIndicator = ModsIndicator()
                        +selectedModsIndicator
                    }
                }

                +UIContainer().apply {
                    anchor = Anchor.CenterRight
                    origin = Anchor.CenterRight
                    height = FillParent

                    searchInput = ModMenuSearchInput().apply {
                        width = 400f
                        height = FillParent
                        onSearchTermUpdate = { searchTerm ->
                            modSections.forEach { it.onSearchTermUpdate(searchTerm) }

                            if (modPresetsSection.isVisible) {
                                modPresetsSection.onSearchTermUpdate(searchTerm)
                            }
                        }
                    }

                    +searchInput

                    +UISprite().apply {
                        textureRegion = ResourceManager.getInstance().getTexture("search-small")
                        size = Vec2(52f, 28f)
                        anchor = Anchor.CenterRight
                        origin = Anchor.CenterRight
                        applyTheme = { color = it.accentColor }
                    }
                }
            }

            +UIScrollableContainer().apply {
                width = FillParent
                height = FillParent
                scrollAxes = Axes.X
                flexRules { grow = 1f }

                +UILinearContainer().apply {
                    orientation = Orientation.Horizontal
                    width = MatchContent
                    height = FillParent
                    spacing = 16f
                    padding = Vec4(60f, 0f)

                    modPresetsSection = ModMenuPresetsSection()
                    +modPresetsSection

                    val mods = allModsInstances

                    ModType.entries.forEach { type ->
                        val sectionName = StringTable.get(type.stringId)
                        val sectionToggles = mods.filter { it !is IMigratableMod && it.isUserPlayable && it.type == type }.map { ModMenuToggle(it) }

                        if (sectionToggles.isEmpty()) {
                            return@forEach
                        }

                        modToggles.addAll(sectionToggles)

                        val section = ModMenuSection(sectionName, sectionToggles)

                        +section
                        modSections.add(section)
                    }
                }
            }

            +UIContainer().apply {
                width = FillParent
                height = MatchContent
                padding = Vec4(60f, 12f)

                onUpdateTick = {
                    val buttonHeight = Multiplayer.roomScene?.chat?.buttonHeight ?: 0f

                    paddingBottom = if (Multiplayer.isConnected) buttonHeight + 12f else 12f
                }

                +UILinearContainer().apply {
                    orientation = Orientation.Horizontal
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    spacing = 10f

                    arBadge = StatisticsBadge().apply {
                        label = "AR"
                        value = "0.00"
                    }

                    odBadge = StatisticsBadge().apply {
                        label = "OD"
                        value = "0.00"
                    }

                    csBadge = StatisticsBadge().apply {
                        label = "CS"
                        value = "0.00"
                    }

                    hpBadge = StatisticsBadge().apply {
                        label = "HP"
                        value = "0.00"
                    }

                    bpmBadge = StatisticsBadge { it.roundToInt().toString() }.apply {
                        label = "BPM"
                        value = "0.0"
                    }

                    +arBadge
                    +odBadge
                    +csBadge
                    +hpBadge
                    +bpmBadge
                }

                +UILinearContainer().apply {
                    orientation = Orientation.Horizontal
                    anchor = Anchor.CenterRight
                    origin = Anchor.CenterRight
                    spacing = 10f

                    starRatingBadge = StarRatingBadge()
                    +starRatingBadge

                    rankedBadge = badge {
                        text = "Ranked"
                        background!!.color = Color4(0xFF83DF6B)
                        color = Color4(0xFF161622)
                        applyTheme = {}
                    }

                    scoreMultiplierBadge = StatisticsBadge { "%.2fx".format(it) }.apply {
                        label = "Score"
                        value = "1.00x"
                    }

                    +scoreMultiplierBadge
                }
            }
        })

        // Customizations menu
        attachChild(customizationMenu)

        modPresetsSection.loadPresets()
    }


    //region Calculation

    fun cancelCalculationJob() {
        calculationJob?.cancel(CancellationException("Difficulty calculation has been cancelled."))
        calculationJob = null
    }

    private fun parseBeatmap() {
        cancelCalculationJob()

        val selectedBeatmap = GlobalManager.getInstance().selectedBeatmap ?: return
        // The scene may change before the calculation is done.
        val isOnSongSelect = isSongSelectActive

        calculationJob = async scope@{
            val job = coroutineContext.job

            // Discards results of a calculation that has been canceled or replaced by the time the update thread
            // applies them.
            fun applyResults(block: () -> Unit) = updateThread {
                if (calculationJob === job) {
                    block()
                }
            }

            val difficultyAlgorithm = Config.getDifficultyAlgorithm()
            val gameMode = if (difficultyAlgorithm == droid) GameMode.Droid else GameMode.Standard

            val beatmap = try {
                BeatmapCache.getBeatmap(selectedBeatmap, true, gameMode, this)
            } catch (e: Exception) {
                when (e) {
                    is IOException, is IllegalArgumentException -> null
                    else -> throw e
                }
            }

            val songMenu = GlobalManager.getInstance().songMenu

            if (beatmap == null) {
                ensureActive()
                applyResults {
                    if (isOnSongSelect) {
                        SongSelect.setStarRatingDisplay(0.0)
                    } else {
                        songMenu.setStarsDisplay(0f)
                    }
                }
                return@scope
            }

            if (selectedBeatmap.needsDifficultyCalculation) {
                val newInfo = BeatmapInfo(beatmap, selectedBeatmap.dateImported, true)
                selectedBeatmap.apply(newInfo)
                DatabaseManager.beatmapInfoTable.update(newInfo)
            }

            // Copy the mods to avoid concurrent modification
            val mods = enabledMods.deepCopy().values
            val difficulty = beatmap.difficulty.clone()
            val rate = mods.calculateRate(Double.POSITIVE_INFINITY)

            difficulty.applyMods(gameMode, mods, true, this@scope)

            ensureActive()

            applyResults {
                // This is needed to give the mod a reference to the beatmap's default difficulty values.
                enabledMods.ofType<ModDifficultyAdjust>()?.setDefaultDifficulty(beatmap.difficulty)

                customizationMenu.updateComponents()

                arBadge.updateValue(selectedBeatmap.approachRate, difficulty.ar)
                odBadge.updateValue(selectedBeatmap.overallDifficulty, difficulty.od)
                csBadge.updateValue(selectedBeatmap.circleSize, difficulty.difficultyCS)
                hpBadge.updateValue(selectedBeatmap.hpDrainRate, difficulty.hp)
                bpmBadge.updateValue(selectedBeatmap.mostCommonBPM, selectedBeatmap.mostCommonBPM * rate)

                scoreMultiplierBadge.updateValue(1f, ScoreMultiplierCalculator(beatmap.difficulty).calculateFor(enabledMods.values).toFloat())
            }

            ensureActive()

            val attributes = when (difficultyAlgorithm) {
                droid -> calculateDroidDifficulty(beatmap, mods, this@scope)
                standard -> calculateStandardDifficulty(beatmap, mods, this@scope)
            }

            ensureActive()

            applyResults {
                starRatingBadge.rating = attributes.starRating

                if (isOnSongSelect) {
                    SongSelect.setDifficultyStatistics(selectedBeatmap)
                    SongSelect.setStarRatingDisplay(attributes.starRating)
                } else {
                    songMenu.changeDimensionInfo(selectedBeatmap)
                    songMenu.setStarsDisplay(attributes.starRating.toFloat())
                }
            }
        }
    }

    //endregion

    //region Visibility

    /**
     * Whether the new [SongSelect] scene is the scene this menu is shown on top of.
     */
    private val isSongSelectActive
        get() = GlobalManager.getInstance().engine.scene === SongSelect

    override fun show() {
        GlobalManager.getInstance().engine.scene.setChildScene(
            this,
            false,
            true,
            true
        )

        // Do not show mod presets in multiplayer.
        modPresetsSection.isVisible = !Multiplayer.isMultiplayer

        if (modPresetsSection.isVisible) {
            modPresetsSection.onSearchTermUpdate(searchInput.value)
        }

        // Ensure mods and customizations that can be enabled by the user are displayed and enabled.
        updateModButtonVisibility()
        updateCustomizationMenuEnabledStates()

        // Only parsing to update mod's specific settings defaults, specially those which rely on the original beatmap data.
        parseBeatmap()
    }

    override fun back() {
        back(true)
    }

    fun back(updatePlayerMods: Boolean) {

        if (Multiplayer.isConnected) {
            val gameScene = GlobalManager.getInstance().gameScene
            val isInGameplay = gameScene != null &&
                GlobalManager.getInstance().engine.scene == gameScene.scene

            if (!isInGameplay) {
                Multiplayer.roomScene?.chat?.show()
                Multiplayer.roomScene?.isWaitingForModsChange?.set(true)

                // The room mods are the same as the host mods
                if (Multiplayer.isRoomHost) {
                    setRoomMods(enabledMods.serializeMods())
                } else if (updatePlayerMods) {
                    setPlayerMods(enabledMods.serializeMods())
                } else {
                    Multiplayer.roomScene?.isWaitingForModsChange?.set(false)
                }
            }
        }

        super.back()
    }

    //endregion

    //region Mods

    fun setMods(mods: RoomMods, isFreeMod: Boolean) {
        if (isFreeMod) {
            for ((_, mod) in enabledMods.toList()) {
                if (mod.isValidForMultiplayerAsFreeMod) {
                    continue
                }

                if (mod !in mods) {
                    removeMod(mod)
                }
            }
        } else {
            clear()
        }

        for (mod in mods.values) {
            if (!mod.isValidForMultiplayer) {
                continue
            }

            if (!isFreeMod || !mod.isValidForMultiplayerAsFreeMod) {
                addMod(mod)
            }
        }

        if (!Multiplayer.isRoomHost) {
            val doubleTime = enabledMods.ofType<ModDoubleTime>()
            val nightCore = enabledMods.ofType<ModNightCore>()

            if (Config.isUseNightcoreOnMultiplayer() && doubleTime != null) {
                removeMod(doubleTime)
                addMod(ModNightCore())
            } else if (!Config.isUseNightcoreOnMultiplayer() && nightCore != null) {
                removeMod(nightCore)
                addMod(ModDoubleTime())
            }
        }

        if (ModScoreV2::class in mods) {
            addMod(ModScoreV2())
        } else {
            removeMod(ModScoreV2())
        }

        updateModButtonVisibility()
    }

    fun updateModButtonVisibility() {
        modToggles.forEach {
            it.updateVisibility(searchInput.value)
            it.applyCompatibilityState()
        }

        // Update section visibility after toggles have been updated since it may not need to be visible anymore.
        modSections.forEach { it.updateVisibility() }
    }

    fun updateCustomizationMenuEnabledStates() {
        customizationMenu.updateComponentEnabledStates()
    }

    fun clear() {
        cancelCalculationJob()

        val room = Multiplayer.room
        val isHost = Multiplayer.isRoomHost

        enabledMods.toList().forEach {
            val mod = it.second

            if (room != null) {
                // For non-host in multiplayer, we want to keep mods that are not allowed to be selected by the player
                // since only the host can change those mods.
                if (!isHost && room.gameplaySettings.isFreeMod && !mod.isValidForMultiplayerAsFreeMod) {
                    return@forEach
                }

                // Special handling for the ScoreV2 mod, which is used by the ScoreV2 win condition.
                if (mod is ModScoreV2) {
                    return@forEach
                }
            }

            removeMod(mod::class)
        }
    }

    fun queueModChange(mod: Mod) = synchronized(modChangeQueue) {
        // Adding to first place in case it is already queued.
        if (modChangeQueue.isEmpty() || modChangeQueue.first() != mod) {
            if (modChangeQueue.isNotEmpty()) {
                modChangeQueue.remove(mod)
            }
            modChangeQueue.addFirst(mod)
        }
    }

    override fun onManagedUpdate(deltaTimeSec: Float) {

        if (modChangeQueue.isNotEmpty()) {
            onModsChanged()
        }

        super.onManagedUpdate(deltaTimeSec)
    }

    private fun onModsChanged() = synchronized(modChangeQueue) {
        val enabledMods = enabledMods.values.toList()
        val isRanked = enabledMods.isEmpty() || enabledMods.none { !it.isRanked }

        rankedBadge.apply {
            text = if (isRanked) "Ranked" else "Unranked"

            clearEntityModifiers()
            colorTo(if (isRanked) Color4(0xFF161622) else Theme.current.accentColor, 0.1f)

            background!!.clearEntityModifiers()
            background!!.colorTo(if (isRanked) Color4(0xFF83DF6B) else Theme.current.accentColor * 0.15f, 0.1f)
        }

        modToggles.forEach {
            it.hasIncompatibility =
                !it.isSelected && enabledMods.any { m -> !it.mod.isCompatibleWith(m) || !m.isCompatibleWith(it.mod) }
        }

        val selectedBeatmap = GlobalManager.getInstance().selectedBeatmap
        scoreMultiplierBadge.updateValue(1f, ScoreMultiplierCalculator(selectedBeatmap?.getBeatmapDifficulty()).calculateFor(enabledMods).toFloat())

        customizeButton.isEnabled = !customizationMenu.isEmpty()

        if (modChangeQueue.any { it is IModApplicableToTrackRate }) {
            if (isSongSelectActive) {
                SongSelect.updateMusicEffects()
            } else {
                GlobalManager.getInstance().songMenu.updateMusicEffects()
            }
        }
        modChangeQueue.clear()

        parseBeatmap()

        selectedModsIndicator.mods = enabledMods
        modPresetsSection.onModsChanged()

        if (isSongSelectActive) {
            SongSelect.onModsChanged()
        }
    }

    fun addMod(mod: Mod) {

        if (mod in enabledMods) {
            return
        }
        enabledMods.put(mod)

        modToggles.forEach { button ->

            val wasSelected = button.isSelected
            button.isSelected = button.mod::class in enabledMods

            if (button.mod::class == mod::class) {
                button.mod = mod
            }

            // Handle incompatible mods with the selected mod.
            if (wasSelected && !button.isSelected) {
                customizationMenu.onModRemoved(button.mod)
                button.mod = button.mod::class.createInstance()
            }
        }

        customizationMenu.onModAdded(mod)
        queueModChange(mod)
    }

    fun removeMod(mod: Mod) = removeMod(mod::class)

    fun removeMod(modClass: KClass<out Mod>) {

        if (modClass !in enabledMods) {
            return
        }

        val toggle = modToggles.find { it.mod::class == modClass } ?: return

        enabledMods.remove(modClass)

        toggle.isSelected = false

        customizationMenu.onModRemoved(toggle.mod)
        queueModChange(toggle.mod)

        toggle.mod = modClass.createInstance()
    }

    //endregion

    //region Components

    private class StatisticsBadge(
        private val formatter: (Float) -> String = { "%.2f".format(it) }
    ) : UILabeledBadge() {
        private val counter = RollingFloatCounter(0f).apply {
            rollingEasing = Easing.OutQuint
            rollingDuration = 0.3f
        }

        init {
            registerUpdateHandler(counter)
        }

        fun updateValue(initialValue: Float, finalValue: Float) {
            if (counter.targetValue == finalValue) {
                return
            }

            counter.targetValue = finalValue

            valueEntity.clearEntityModifiers()
            valueEntity.colorTo(Color4(when {
                initialValue < finalValue -> 0xFFF78383
                initialValue > finalValue -> 0xFF40CF5D
                else -> 0xFFFFFFFF
            }), counter.rollingDuration, counter.rollingEasing)
        }

        override fun onManagedUpdate(deltaTimeSec: Float) {
            if (counter.isRolling) {
                valueEntity.text = formatter(counter.currentValue)
            }

            super.onManagedUpdate(deltaTimeSec)
        }
    }

    //endregion

}


