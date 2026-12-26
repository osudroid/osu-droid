package ru.nsu.ccfit.zuev.osu.menu;

import com.reco1l.verktex.texture.TextureReference;
import kotlin.Unit;
import androidx.annotation.NonNull;
import com.reco1l.verktex.input.InputEvent;
import com.reco1l.verktex.data.DimensionKt;
import com.reco1l.verktex.ui.container.ClickableContainer;
import android.util.Log;

import com.osudroid.data.BeatmapInfo;
import com.osudroid.data.DatabaseManager;
import com.osudroid.multiplayer.Multiplayer;
import com.osudroid.utils.Execution;
import com.osudroid.utils.ModUtils;

import com.reco1l.verktex.data.LayoutConstraints;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.data.Vec2;
import com.reco1l.verktex.input.PointerEvent;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.ui.Component;
import com.reco1l.verktex.ui.Scene;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.text.Text;
import org.jetbrains.annotations.Nullable;

import ru.nsu.ccfit.zuev.osu.*;
import ru.nsu.ccfit.zuev.osu.game.GameHelper;
import ru.nsu.ccfit.zuev.osu.helper.StringTable;
import ru.nsu.ccfit.zuev.osu.online.OnlineManager;
import ru.nsu.ccfit.zuev.osu.scoring.BeatmapLeaderboardScoringMode;

import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class ScoreBoard extends Container {
    private final Scene mainScene;
    private final MenuItemListener listener;
    private final Text loadingText;
    private float percentShow = -1;
    private boolean showOnlineScores = false;
    private BeatmapInfo lastBeatmapInfo;
    private boolean wasOnline = false;

    private float maxY = 100500;
    private int pointerId = -1;
    private float initialY = -1;
    private float touchY = 0;
    private float camY = -146;
    private float velocityY = 0;
    private float secPassed = 0;
    private float tapTime = 0;
    private float height = 0;
    private ArrayList<ScoreBoardItem> scoreItems = null;
    private BeatmapLeaderboardScoringMode currentScoringMode;

    private LoadTask currentTask;

    private Runnable currentAvatarTask;

    private final ExecutorService loadExecutor = Executors.newSingleThreadExecutor();


    public ScoreBoard(final Scene scene, final Container layer, final MenuItemListener listener) {
        this.mainScene = scene;
        layer.plusAssign(this);

        this.loadingText = ResourceManager.getInstance().getFont("strokeFont").createText("");
        this.loadingText.setPosition(5, 230);
        this.plusAssign(this.loadingText);

        this.listener = listener;
    }

    private String formatScore(StringBuilder sb, long score) {
        sb.setLength(0);
        sb.append(Math.abs(score));
        for (int i = sb.length() - 3; i > 0; i -= 3) {
            sb.insert(i, ' ');
        }
        return sb.toString();
    }

    private String formatPP(StringBuilder sb, int pp) {
        sb.setLength(0);
        sb.append(pp);
        return sb.toString();
    }

    private void initFromOnline(BeatmapInfo beatmapInfo) {
        currentScoringMode = Config.getBeatmapLeaderboardScoringMode();

        if (currentScoringMode == BeatmapLeaderboardScoringMode.SCORE) {
            loadingText.setText("Loading score leaderboard...");
        } else {
            loadingText.setText("Loading pp leaderboard...");
        }

        currentTask = new LoadTask(true) {

            @Override
            public void run() {
                if (GlobalManager.getInstance().getSelectedBeatmap() != beatmapInfo) {
                    return;
                }

                List<String> scores;

                try {
                    scores = OnlineManager.getInstance().getTop(beatmapInfo.getMD5());
                } catch (OnlineManager.OnlineManagerException e) {
                    Log.e("Scoreboard", "Failed to load scores from online.", e);

                    if (isActive()) {
                        loadingText.setText("Cannot load scores");
                    }
                    return;
                }

                if (!isActive()) {
                    return;
                }

                loadingText.setText(OnlineManager.getInstance().getFailMessage());

                boolean isPPScoringMode = currentScoringMode == BeatmapLeaderboardScoringMode.PP;
                var username = OnlineManager.getInstance().getUsername();
                var items = new ArrayList<ScoreBoardItem>(scores.size());
                var rows = new ArrayList<ScoreItem>(scores.size());
                var sb = new StringBuilder();

                float nextTotal = 0;

                for (int i = 0; i < scores.size() && isActive(); ++i) {

                    var data = scores.get(i).split("\\s+");

                    if (data.length < 9 || data.length > 10) {
                        continue;
                    }

                    var isInLeaderboard = data.length == 9;
                    var isPersonalBest = data.length == 10 || data[1].equals(username);

                    var scoreID = Integer.parseInt(data[0]);
                    var playerName = isPersonalBest ? username : data[1];
                    var score = Long.parseLong(data[2]);
                    var pp = Float.parseFloat(data[3]);
                    var combo = Integer.parseInt(data[4]);
                    var mark = data[5];
                    var mods = data[6];
                    var accuracy = Float.parseFloat(data[7]);
                    var avatarURL = data[8];
                    var beatmapRank = isPersonalBest && !isInLeaderboard ? Integer.parseInt(data[9]) : (i + 1);

                    sb.setLength(0);
                    var scoreStr = isPPScoringMode ?
                        // For display purposes, we round the pp.
                        formatPP(sb, Math.round(pp)) :
                        formatScore(sb, score);

                    sb.setLength(0);
                    var titleStr = sb.append('#').append(beatmapRank).append(' ').append(playerName)
                            .append('\n')
                            .append(StringTable.format(
                                isPPScoringMode ? com.osudroid.resources.R.string.menu_performance : com.osudroid.resources.R.string.menu_score, scoreStr, combo))
                            .toString();

                    if (i < scores.size() - 1) {
                        String[] nextData = scores.get(i + 1).split("\\s+");

                        if (nextData.length == 9 || nextData.length == 10) {
                            nextTotal = isPPScoringMode ? Float.parseFloat(nextData[3]) : Integer.parseInt(nextData[2]);
                        }
                    } else {
                        nextTotal = 0;
                    }

                    sb.setLength(0);

                    var modString = "";

                    try {
                        modString = ModUtils.deserializeMods(mods).toDisplayModString(false);
                    } catch (final Exception e) {
                        Log.e("ScoreBoard", "Failed to parse mods from local score.", e);
                    }

                    var currentTotal = isPPScoringMode ? pp : score;
                    var diffTotal = Math.round(currentTotal) - Math.round(nextTotal);

                    sb.setLength(0);
                    var accStr = sb.append(modString)
                            .append('\n')
                            .append(StringTable.format("%.2f", GameHelper.Round(accuracy * 100, 2))).append('%')
                            .append('\n')
                            .append(nextTotal == 0 ? "-" : ((diffTotal != 0 ? "+" : "") + diffTotal))
                            .toString();

                    if (!isActive()) {
                        return;
                    }

                    if (isPersonalBest) {
                        rows.add(new ScoreItem(avatarExecutor, titleStr, accStr, mark, true, scoreID, avatarURL, playerName, true));
                    }

                    if (isInLeaderboard) {
                        rows.add(new ScoreItem(avatarExecutor, titleStr, accStr, mark, true, scoreID, avatarURL, playerName, false));

                        var item = new ScoreBoardItem();
                        item.set(beatmapRank, playerName, combo, score, scoreID);
                        items.add(item);
                    }
                }
                showRows(this, rows, items);
            }
        };
        loadExecutor.submit(currentTask);
    }

    private void initFromLocal(BeatmapInfo beatmap) {

        currentTask = new LoadTask(false) {

            @Override
            public void run() {
                if (GlobalManager.getInstance().getSelectedBeatmap() != beatmap) {
                    return;
                }

                DatabaseManager.getScoreInfoTable().migrateScores(beatmap.getMD5(), beatmap.getBeatmapDifficulty());
                var scores = DatabaseManager.getScoreInfoTable().getBeatmapLeaderboard(beatmap.getMD5(), beatmap.getBeatmapDifficulty());

                if (scores.isEmpty() || !isActive()) {

                    // This allows the in-game leaderboard to show even if the local database is empty, it'll append
                    // the player score (because the in-game leaderboard assumes that the board finished loading only
                    // if the scores list isn't null).
                    if (isActive()) {
                        scoreItems = new ArrayList<>();
                    }
                    return;
                }

                var items = new ArrayList<ScoreBoardItem>(scores.size());
                var rows = new ArrayList<ScoreItem>(scores.size());
                var sb = new StringBuilder();

                long nextTotalScore;

                for (int i = 0; i < scores.size() && isActive(); ++i) {

                    var scored = scores.get(i);
                    var score = scored.getScoreInfo();
                    var effectiveScore = scored.getEffectiveScore();

                    sb.setLength(0);
                    var totalScore = formatScore(sb, effectiveScore);

                    sb.setLength(0);
                    var titleStr = sb.append('#').append(i + 1).append(' ').append(score.getPlayerName())
                            .append('\n')
                            .append(StringTable.format(com.osudroid.resources.R.string.menu_score, totalScore, score.getMaxCombo()))
                            .toString();

                    if (i < scores.size() - 1) {
                        nextTotalScore = scores.get(i + 1).getEffectiveScore();
                    } else {
                        nextTotalScore = 0;
                    }

                    sb.setLength(0);

                    var modString = "";

                    try {
                        modString = ModUtils.deserializeMods(score.getMods()).toDisplayModString(false);
                    } catch (final Exception e) {
                        Log.e("ScoreBoard", "Failed to parse mods from local score.", e);
                    }

                    var diffTotalScore = effectiveScore - nextTotalScore;

                    sb.setLength(0);
                    var accStr = sb.append(modString)
                            .append('\n')
                            .append(StringTable.format("%.2f", GameHelper.Round(score.getAccuracy() * 100, 2))).append('%')
                            .append('\n')
                            .append(nextTotalScore == 0 ? "-" : ((diffTotalScore != 0 ? "+" : "") + diffTotalScore))
                            .toString();

                    if (!isActive()) {
                        return;
                    }

                    rows.add(new ScoreItem(avatarExecutor, titleStr, accStr, score.getMark(), false, (int) score.getId(), null, null, false));

                    var item = new ScoreBoardItem();
                    item.set(i + 1, score.getPlayerName(), score.getMaxCombo(), effectiveScore, (int) score.getId());
                    items.add(item);
                }
                showRows(this, rows, items);
            }
        };
        loadExecutor.submit(currentTask);
    }

    private void showRows(LoadTask task, List<ScoreItem> rows, ArrayList<ScoreBoardItem> items) {
        // Only the update thread may change the children, because it iterates and clears them.
        Execution.updateThread(() -> {
            if (!task.isActive()) {
                return;
            }

            for (var row : rows) {
                if (row.isPersonalBest) {
                    add(0, row);
                } else {
                    plusAssign(row);
                }
            }

            scoreItems = items;
            percentShow = 0;
        });
    }

    public synchronized void init(final BeatmapInfo beatmapInfo) {
        if (lastBeatmapInfo == beatmapInfo && showOnlineScores == wasOnline && wasOnline &&
                Config.getBeatmapLeaderboardScoringMode() == currentScoringMode) {
            return;
        }

        if (currentTask != null && currentTask.avatarExecutor != null)
            currentTask.avatarExecutor.shutdownNow();

        loadingText.setText("");
        lastBeatmapInfo = beatmapInfo;
        wasOnline = showOnlineScores;
        scoreItems = null;

        Execution.updateThread(() -> {

            clearChildren();
            currentAvatarTask = null;
            plusAssign(loadingText);

            if (beatmapInfo == null)
                return;

            if (OnlineManager.getInstance().isStayOnline() && showOnlineScores) {
                initFromOnline(beatmapInfo);
                return;
            }

            initFromLocal(beatmapInfo);
        });
    }

    @Override
    protected void onUpdate(FrameClock clock)
    {
        super.onUpdate(clock);
        float pSecondsElapsed = clock.getElapsedFrameTime();
        secPassed += pSecondsElapsed;

        // The first child is always the loading text, and only leaderboard items need to be updated.
        if (getChildCount() <= 1) {
            return;
        }

        if (percentShow == -1) {
            float y = -camY;

            var count = getChildCount();
            for (int i = 0; i < count; i++)
            {
                var child = get(i);

                if (!(child instanceof ScoreItem sprite))
                    continue;

                sprite.setPosition(sprite.getPosition().getX(), y);
                y += 0.8f * (sprite.itemHeight - 32);
            }

            y += camY;
            camY += velocityY * pSecondsElapsed;
            maxY = y - 0.8f * (Config.getRES_HEIGHT() - 110 - (height - 32));

            if (camY <= -146 && velocityY < 0 || camY > maxY && velocityY > 0) {
                camY -= velocityY * pSecondsElapsed;
                velocityY = 0;
            }

            if (Math.abs(velocityY) > 500 * pSecondsElapsed) {
                velocityY -= 10 * pSecondsElapsed * Math.signum(velocityY);
            } else {
                velocityY = 0;
            }
        } else {
            percentShow += pSecondsElapsed * 4;
            if (percentShow > 1) {
                percentShow = 1;
            }

            var count = getChildCount();
            for (int i = 0; i < count; i++)
            {
                var child = get(i);

                if (!(child instanceof ScoreItem sprite))
                    continue;

                sprite.setPosition(-160, 146 + 0.8f * percentShow * i * (sprite.itemHeight - 32));
            }

            if (percentShow == 1) {
                percentShow = -1;
            }
        }
    }

    /**
     * Scrolls the board with a press on one of its items once it's dragged, the item letting the press go then.
     */
    @Override
    public boolean onInputEvent(@NonNull InputEvent event) {
        boolean consumed = super.onInputEvent(event);

        if (!(event instanceof PointerEvent pointer)) {
            return consumed;
        }

        float eventY = toLocalSpaceFromScene(pointer.getX(), pointer.getY()).getY();

        if (pointer.getAction() == PointerEvent.Action.Down) {
            if (consumed && pointerId == -1) {
                velocityY = 0;
                touchY = eventY;
                initialY = eventY;
                tapTime = secPassed;
                pointerId = pointer.getPointerId();
            }
            return consumed;
        }

        if (pointer.getPointerId() != pointerId) {
            return consumed;
        }

        if (pointer.getAction() == PointerEvent.Action.Move) {
            if (!consumed) {
                camY = Math.max(-146, Math.min(camY - (eventY - touchY), maxY));
                touchY = eventY;
            }
            return true;
        }

        // Released: the board goes on with the speed of the drag, unless the press was a tap.
        if (!consumed && secPassed - tapTime >= 0.001f) {
            velocityY = (initialY - eventY) / (secPassed - tapTime);
        }
        pointerId = -1;
        return consumed;
    }

    public boolean isShowOnlineScores() {
        return showOnlineScores;
    }

    public void setShowOnlineScores(boolean showOnlineScores) {
        this.showOnlineScores = showOnlineScores;
    }

    @Nullable
    public ArrayList<ScoreBoardItem> getScoreBoardItems() {
        return scoreItems;
    }


    private abstract class LoadTask implements Runnable {

        protected final ExecutorService avatarExecutor;

        LoadTask(boolean fromOnline) {
            avatarExecutor = fromOnline ? Executors.newSingleThreadExecutor() : null;
        }

        protected final boolean isActive() {
            return currentTask == this;
        }

    }


    private class ScoreItem extends ClickableContainer {


        // The URL of the avatar loaded for this item.
        private String loadedAvatarURL;

        private Runnable avatarTask;

        private final ExecutorService avatarExecutor;

        private final String username;

        private final int scoreID;

        private final float itemHeight;

        private final boolean showOnline;

        private final boolean isPersonalBest;

        // The old engine's sprite drew itself in its color and alpha, without tinting what's attached to it.
        private final Sprite background;


        private ScoreItem(
                ExecutorService avatarExecutor,
                String title,
                String acc,
                String markStr,
                boolean showOnline,
                int scoreID,
                String avaURL,
                String username,
                boolean isPersonalBest) {
            TextureReference backgroundTexture = ResourceManager.getInstance().getTexture("menu-button-background");
            background = new Sprite(backgroundTexture);
            background.setScaleType(ScaleType.Stretch);
            plusAssign(background);

            setPosition(-150, 40);

            this.avatarExecutor = avatarExecutor;
            this.showOnline = showOnline;
            this.isPersonalBest = isPersonalBest;
            this.username = username;
            this.scoreID = scoreID;

            var shouldLoadAvatar = showOnlineScores
                    && Config.getLoadAvatar()
                    && avaURL != null
                    && avatarExecutor != null;

            int baseX = shouldLoadAvatar ? 90 : 0;
            var baseY = 0f;

            if (isPersonalBest) {

                var topText = ResourceManager.getInstance().getFont("strokeFont").createText("Personal Best");
                Vec2 topTextSize = topText.measure(LayoutConstraints.Unbounded);

                plusAssign(topText);
                baseY = topTextSize.getY() + 5;

                topText.setPosition((backgroundTexture.getRegion().getDisplayWidth() + baseX - topTextSize.getX()) / 2f, 20f);
                topText.setScale(0.8f);

                itemHeight = baseY + 120;

            } else {
                itemHeight = 107;
            }

            float itemWidth = 724 * 1.1f;
            setSize(itemWidth, itemHeight);
            background.setSize(itemWidth, itemHeight);

            // The old engine scaled around the center of the texture's own size, set as it was made.
            setScaleOrigin(new Vec2(backgroundTexture.getRegion().getDisplayWidth() / 2f / itemWidth, backgroundTexture.getRegion().getDisplayHeight() / 2f / itemHeight));
            setScale(0.65f);
            camY = -146;

            background.setColor(0, 0, 0);
            background.setAlpha(0.5f);

            float finalBaseY = baseY;
            avatarTask = shouldLoadAvatar ? new Runnable() {

                @Override
                public void run() {
                    var texture = ResourceManager.getInstance().getTexture("emptyavatar");

                    if (!avatarExecutor.isShutdown() && OnlineManager.getInstance().loadAvatarToTextureManager(avaURL)) {
                        loadedAvatarURL = avaURL;
                        var avatarTexture = ResourceManager.getInstance().getAvatarTextureIfLoaded(avaURL);
                        if (avatarTexture != null)
                            texture = avatarTexture;
                    }

                    var avatarRegion = texture;

                    Execution.updateThread(() -> {
                        if (getParent() == null) {
                            onDetached();
                            return;
                        }

                        var avatar = new Sprite(avatarRegion);
                        avatar.setPosition(55, finalBaseY + 12);
                        avatar.setSize(90, 90);
                        avatar.setScaleType(ScaleType.Stretch);
                        plusAssign(avatar);

                        if (currentAvatarTask == this)
                            currentAvatarTask = null;
                    });
                }
            } : null;


            var text = ResourceManager.getInstance().getFont("font").createText(title);
            text.setPosition(baseX + 160, baseY + 20);
            var accText = ResourceManager.getInstance().getFont("smallFont").createText(acc);
            accText.setPosition(670, baseY + 12);
            var markTexture = ResourceManager.getInstance().getTexture("ranking-" + markStr + "-small");
            var mark = new Sprite(markTexture);

            text.setScale(1.2f);
            mark.setScale(1.5f);
            mark.setPosition(baseX + markTexture.getRegion().getDisplayWidth() / 2 + 60, baseY + 35);
            plusAssign(text);
            plusAssign(accText);
            plusAssign(mark);

            height = itemHeight;

            // Dragged farther, it scrolls the board.
            setDragTolerance(DimensionKt.getPx(10f));

            setOnActionDown(() -> {
                background.setAlpha(0.8f);
                listener.stopScroll(getPosition().getY());
                return Unit.INSTANCE;
            });
            setOnActionCancel(() -> {
                background.setAlpha(0.5f);
                return Unit.INSTANCE;
            });
            setOnActionUp(() -> {
                background.setAlpha(0.5f);

                if (!Multiplayer.isMultiplayer) {
                    listener.openScore(scoreID, showOnline, username);
                    GlobalManager.getInstance().getScoring().setReplayID(scoreID);
                }
                return Unit.INSTANCE;
            });
            setOnActionLongPress(() -> {
                background.setAlpha(0.5f);

                if (!Multiplayer.isMultiplayer && scoreID != -1 && !showOnlineScores) {
                    GlobalManager.getInstance().getSongMenu().showDeleteScoreMenu(scoreID);
                }
                return Unit.INSTANCE;
            });
        }

        @Override
        public void onDetached()
        {
            super.onDetached();

            if (loadedAvatarURL != null)
                // Ensure texture unloading happens in the next tick of the
                // update thread to prevent concurrency problems.
                Execution.updateThread(() -> ResourceManager.getInstance().unloadAvatarTexture(loadedAvatarURL));
        }

        @Override
        protected void onUpdate(FrameClock clock)
        {
            super.onUpdate(clock);

            // This is to avoid loading avatars when the scene was changed (game started or user gone back to main menu).
            if (avatarTask != null && currentAvatarTask == null) {

                var task = avatarTask;
                avatarTask = null;
                currentAvatarTask = task;

                try {
                    avatarExecutor.submit(task);
                } catch (RejectedExecutionException e) {
                    if (currentAvatarTask == task)
                        currentAvatarTask = null;
                }
            }
        }
    }
}
