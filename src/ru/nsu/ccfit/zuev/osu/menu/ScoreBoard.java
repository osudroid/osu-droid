package ru.nsu.ccfit.zuev.osu.menu;

import android.util.Log;

import com.osudroid.data.BeatmapInfo;
import com.osudroid.data.DatabaseManager;
import com.osudroid.multiplayer.Multiplayer;
import com.osudroid.utils.Execution;
import com.osudroid.utils.ModUtils;

import org.andengine.entity.Entity;
import org.andengine.entity.scene.Scene;
import org.andengine.entity.sprite.Sprite;
import org.andengine.entity.text.Text;
import org.andengine.input.touch.TouchEvent;
import org.andengine.input.touch.detector.ScrollDetector;
import org.andengine.input.touch.detector.SurfaceScrollDetector;
import org.andengine.opengl.texture.region.TextureRegion;
import org.andengine.util.math.MathUtils;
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

public class ScoreBoard extends Entity implements ScrollDetector.IScrollDetectorListener {
    private final Scene mainScene;
    private final MenuItemListener listener;
    private final Text loadingText;
    private float percentShow = -1;
    private boolean showOnlineScores = false;
    private BeatmapInfo lastBeatmapInfo;
    private boolean wasOnline = false;
    private boolean isScroll = false;

    private final SurfaceScrollDetector mScrollDetector;

    private float maxY = 100500;
    private int pointerId = -1;
    private float initialY = -1;
    private Float touchY;
    private float camY = -146;
    private float velocityY = 0;
    private float secPassed = 0;
    private float tapTime = 0;
    private float height = 0;
    private float downTime = -1;
    private int _scoreID = -1;
    private boolean moved = false;
    private volatile ArrayList<ScoreBoardItem> scoreItems = null;
    private BeatmapLeaderboardScoringMode currentScoringMode;

    private LoadTask currentTask;

    private Runnable currentAvatarTask;

    private final ExecutorService loadExecutor = Executors.newSingleThreadExecutor();


    public ScoreBoard(final Scene scene, final Entity layer, final MenuItemListener listener) {
        this.mainScene = scene;
        layer.attachChild(this);

        this.loadingText = new Text(5, 230, ResourceManager.getInstance().getFont("strokeFont"), "", 50);
        this.attachChild(this.loadingText);

        this.listener = listener;
        this.mScrollDetector = new SurfaceScrollDetector(this);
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
                        // setText modifies VBO-backed data. Must be called from the update thread.
                        Execution.updateThread(() -> loadingText.setText("Cannot load scores"));
                    }
                    return;
                }

                if (!isActive()) {
                    return;
                }

                final String failMessage = OnlineManager.getInstance().getFailMessage();
                // setText modifies VBO-backed data. Must be called from the update thread.
                Execution.updateThread(() -> loadingText.setText(failMessage));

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
                    attachChild(row, 0);
                } else {
                    attachChild(row);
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

            detachChildren();
            currentAvatarTask = null;
            camY = -146;
            attachChild(loadingText);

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
    protected void onManagedUpdate(float pSecondsElapsed)
    {
        super.onManagedUpdate(pSecondsElapsed);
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
                var child = getChildByIndex(i);

                if (!(child instanceof Sprite))
                    continue;

                var sprite = (Sprite) child;
                sprite.setPosition(sprite.getX(), y);
                y += 0.8f * (sprite.getHeight() - 32);
            }

            y += camY;
            camY += velocityY * pSecondsElapsed;
            maxY = y - 0.8f * (Config.getRES_HEIGHT() - 110 - (height - 32));

            if (camY <= -146 && velocityY < 0 || camY > maxY && velocityY > 0) {
                camY -= velocityY * pSecondsElapsed;
                velocityY = 0;
                isScroll = false;
            }

            if (Math.abs(velocityY) > 30.0f) {
                // Friction-based deceleration: reduces velocity by ~85% per second, stops in ~0.5s
                velocityY *= Math.max(0.0f, 1.0f - 8.0f * pSecondsElapsed);
            } else {
                velocityY = 0;
                isScroll = false;
            }
        } else {
            percentShow += pSecondsElapsed * 4;
            if (percentShow > 1) {
                percentShow = 1;
            }

            var count = getChildCount();
            int spriteIndex = 0;
            for (int i = 0; i < count; i++)
            {
                var child = getChildByIndex(i);

                if (!(child instanceof Sprite))
                    continue;

                var sprite = (Sprite) child;
                sprite.setPosition(-160, 146 + 0.8f * percentShow * spriteIndex * (sprite.getHeight() - 32));
                spriteIndex++;
            }

            if (percentShow == 1) {
                percentShow = -1;
            }
        }

        if (downTime >= 0) {
            downTime += pSecondsElapsed;
        }

        if (downTime > 0.5f) {
            moved = true;
            if (!Multiplayer.isMultiplayer && _scoreID != -1 && !showOnlineScores) {
                GlobalManager.getInstance().getSongMenu().showDeleteScoreMenu(_scoreID);
            }
            downTime = -1;
        }
    }

    private float cumulativeDistY = 0;

    @Override
    public void onScrollStarted(ScrollDetector pScrollDetector, int pPointerID, float pDistanceX, float pDistanceY) {
        velocityY = 0;
        pointerId = pPointerID;
        tapTime = secPassed;
        cumulativeDistY = 0;
        isScroll = true;
    }

    @Override
    public void onScroll(ScrollDetector pScrollDetector, int pPointerID, float pDistanceX, float pDistanceY) {
        if (pointerId != -1 && pointerId != pPointerID) {
            return;
        }
        isScroll = true;
        camY -= pDistanceY;
        if (camY <= -146) {
            camY = -146;
            velocityY = 0;
        } else if (camY >= maxY) {
            camY = maxY;
            velocityY = 0;
        }
        cumulativeDistY += pDistanceY;
    }

    @Override
    public void onScrollFinished(ScrollDetector pScrollDetector, int pPointerID, float pDistanceX, float pDistanceY) {
        if (pointerId == -1 || pointerId == pPointerID) {
            cumulativeDistY += pDistanceY;
            if (secPassed - tapTime > 0.001f) {
                // Negate: during scroll camY -= pDistanceY, but update applies camY += velocityY * dt,
                // so velocity must have opposite sign to pDistanceY to continue in the same direction.
                velocityY = -(cumulativeDistY / (secPassed - tapTime));
            } else {
                velocityY = 0;
                isScroll = false;
            }
            pointerId = -1;
            initialY = -1;
        }
    }

    // Legacy method kept for reference (no longer an override)
    public void onScrollLegacy(ScrollDetector pScrollDetector, TouchEvent pTouchEvent, float pDistanceX, float pDistanceY) {
        switch (pTouchEvent.getAction()) {
            case TouchEvent.ACTION_DOWN:
                velocityY = 0;
                touchY = pTouchEvent.getY();
                pointerId = pTouchEvent.getPointerID();
                tapTime = secPassed;
                initialY = touchY;
                isScroll = true;
                break;
            case TouchEvent.ACTION_MOVE:
                if (pointerId == -1 || pointerId == pTouchEvent.getPointerID()) {
                    isScroll = true;
                    if (initialY == -1) {
                        velocityY = 0;
                        touchY = pTouchEvent.getY();
                        pointerId = pTouchEvent.getPointerID();
                        tapTime = secPassed;
                        initialY = touchY;
                    }

                    final float dy = pTouchEvent.getY() - touchY;

                    camY -= dy;
                    touchY = pTouchEvent.getY();
                    if (camY <= -146) {
                        camY = -146;
                        velocityY = 0;
                    } else if (camY >= maxY){
                        camY = maxY;
                        velocityY = 0;
                    }
                }
                break;
            default:
                if (pointerId == -1 || pointerId == pTouchEvent.getPointerID()) {
                    touchY = null;

                    if (secPassed - tapTime < 0.001f || initialY == -1) {
                        velocityY = 0;
                        isScroll = false;
                    } else {
                        velocityY = (initialY - pTouchEvent.getY()) / (secPassed - tapTime);
                        isScroll = true;
                    }

                    pointerId = -1;
                    initialY = -1;
                }
                break;
        }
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


    private class ScoreItem extends Sprite {


        private float dx = 0;

        private float dy = 0;

        private TextureRegion avatarTexture;

        private Runnable avatarTask;

        private final ExecutorService avatarExecutor;

        private final String username;

        private final int scoreID;

        private final boolean showOnline;

        private final boolean isPersonalBest;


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
            super(-150, 40,  ResourceManager.getInstance().getTexture("menu-button-background").deepCopy());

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

                var topText = new Text(
                        getWidth() / 2f,
                        0f,
                        ResourceManager.getInstance().getFont("strokeFont"),
                        "Personal Best");

                attachChild(topText);
                baseY = topText.getHeight() + 5;

                topText.setPosition((getWidth() + baseX - topText.getWidth()) / 2f, 20f);
                topText.setScale(0.8f);

                setHeight(baseY + 120);

            } else {
                setHeight(107);
            }

            setScale(0.65f);
            setWidth(724 * 1.1f);

            setColor(0, 0, 0);
            setAlpha(0.5f);

            float finalBaseY = baseY;
            avatarTask = shouldLoadAvatar ? new Runnable() {

                @Override
                public void run() {
                    var texture = ResourceManager.getInstance().getTexture("emptyavatar");

                    if (!avatarExecutor.isShutdown() && OnlineManager.getInstance().loadAvatarToTextureManager(avaURL)) {
                        avatarTexture = ResourceManager.getInstance().getAvatarTextureIfLoaded(avaURL);

                        if (avatarTexture != null)
                            texture = avatarTexture;
                    }

                    var avatar = texture;

                    Execution.updateThread(() -> {
                        if (getParent() == null) {
                            onDetached();
                            return;
                        }
                        attachChild(new Sprite(55, finalBaseY + 12, 90, 90, avatar));

                        if (currentAvatarTask == this)
                            currentAvatarTask = null;
                    });
                }
            } : null;


            var text = new Text(baseX + 160, baseY + 20, ResourceManager.getInstance().getFont("font"), title);
            var accText = new Text(670, baseY + 12, ResourceManager.getInstance().getFont("smallFont"), acc);
            var mark = new Sprite(baseX + 80, baseY + 35, ResourceManager.getInstance().getTexture("ranking-" + markStr + "-small"));

            text.setScale(1.2f);
            mark.setScale(1.5f);
            mark.setPosition(baseX + mark.getWidth() / 2 + 60, mark.getY());
            attachChild(text);
            attachChild(accText);
            attachChild(mark);

            height = getHeight();
        }

        @Override
        public void onAttached()
        {
            mainScene.registerTouchArea(this);
        }

        @Override
        public void onDetached()
        {
            if (avatarTexture != null)
                // Ensure texture unloading happens in the next tick of the
                // update thread to prevent concurrency problems.
                Execution.updateThread(() -> ResourceManager.getInstance().unloadTexture(avatarTexture));

            mainScene.unregisterTouchArea(this);
        }

        @Override
        protected void onManagedUpdate(float pSecondsElapsed)
        {
            super.onManagedUpdate(pSecondsElapsed);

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

        @Override
        public boolean onAreaTouched(TouchEvent event, float localX, float localY) {
            mScrollDetector.onTouchEvent(event);
            mScrollDetector.setEnabled(true);

            if (event.isActionDown()) {
                moved = false;
                setAlpha(0.8f);
                listener.stopScroll(getY() + localY);
                dx = localX;
                dy = localY;
                downTime = 0;
                _scoreID = scoreID;
                return true;
            } else if (event.isActionUp() && !moved && !isScroll) {
                downTime = -1;
                setAlpha(0.5f);

                if (Multiplayer.isMultiplayer)
                    return true;

                listener.openScore(scoreID, showOnline, username);
                GlobalManager.getInstance().getScoring().setReplayID(scoreID);
                return true;
            } else if (event.isActionOutside() || event.isActionMove() && MathUtils.distance(dx, dy, localX, localY) > 10) {
                downTime = -1;
                setAlpha(0.5f);
                moved = true;
            }
            return false;
        }
    }
}

