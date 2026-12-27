package ru.nsu.ccfit.zuev.osu.online;

import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;

import com.google.android.material.snackbar.Snackbar;
import com.osudroid.analytics.FirebaseScoreSubmissionEventLogger;
import com.osudroid.analytics.IScoreSubmissionFirebaseEvents;
import com.osudroid.analytics.ScoreSubmissionFailReason;
import com.osudroid.data.BeatmapInfo;
import com.osudroid.utils.Execution;
import com.osudroid.ui.SendingPanel;

import org.andengine.util.debug.Debug;

import java.util.concurrent.CancellationException;

import kotlinx.coroutines.Job;
import kotlinx.coroutines.JobKt;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.ToastLogger;
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2;

public class OnlineScoring {
    private static final int attemptCount = 5;

    /**
     * The minimum time between the starts of two submission attempts, in milliseconds.
     * <p>
     * Gives the connection time to come back when attempts fail right away.
     */
    private static final long minimumAttemptInterval = 3000;

    private static OnlineScoring instance = null;
    private final Boolean onlineMutex = Boolean.FALSE;
    private final IScoreSubmissionFirebaseEvents events = new FirebaseScoreSubmissionEventLogger();
    private OnlinePanel panel = null;
    private OnlinePanel secondPanel = null;
    private boolean avatarLoaded = false;
    private final Snackbar snackbar = Snackbar.make(
            GlobalManager.getInstance().getMainActivity().getWindow().getDecorView(),
            "", 10000);

    private Job loginJob, profileAssetsJob;

    /**
     * Whether the running profile asset job updates both panels.
     */
    private boolean profileAssetsForBoth = false;

    public static OnlineScoring getInstance() {
        if (instance == null)
            instance = new OnlineScoring();
        return instance;
    }

    public void createPanel() {
        panel = new OnlinePanel();
    }

    public OnlinePanel getPanel() {
        return panel;
    }

    public OnlinePanel createSecondPanel() {
        if (!OnlineManager.getInstance().isStayOnline())
            return null;
        secondPanel = new OnlinePanel();
        secondPanel.setInfo();
        String avatarURL = OnlineManager.getInstance().getAvatarURL();
        secondPanel.setProfile(avatarLoaded && !avatarURL.isEmpty() ? avatarURL : null);
        return secondPanel;
    }

    public OnlinePanel getSecondPanel() {
        return secondPanel;
    }

    public void setPanelMessage(String message, String submessage) {
        panel.setMessage(message, submessage);
        if (secondPanel != null)
            secondPanel.setMessage(message, submessage);
    }

    public void updatePanels() {
        panel.setInfo();
        if (secondPanel != null)
            secondPanel.setInfo();
    }

    public void updatePanelProfiles() {
        final String avatarUrl = OnlineManager.getInstance().getAvatarURL();
        String avatarTexName = avatarLoaded && !avatarUrl.isEmpty() ? avatarUrl : null;
        panel.setProfile(avatarTexName);
        if (secondPanel != null)
            secondPanel.setProfile(avatarTexName);
    }

    public void login() {
        if (!OnlineManager.getInstance().isStayOnline())
            return;
        avatarLoaded = false;

        if (loginJob != null) {
            loginJob.cancel(new CancellationException("Login cancelled"));
        }

        loginJob = Execution.async((scope) -> {
            synchronized (onlineMutex) {
                boolean success = false;

                //Trying to send request
                for (int i = 0; i < 3; i++) {
                    setPanelMessage("Logging in...", "");

                    try {
                        JobKt.ensureActive(scope.getCoroutineContext());
                        success = OnlineManager.getInstance().logIn();
                    } catch (OnlineManager.OnlineManagerException e) {
                        Debug.e("Login error: " + e.getMessage());
                        setPanelMessage("Login failed", "Retrying in 5 sec");
                        try {
                            Thread.sleep(3000);
                        } catch (InterruptedException e1) {
                            break;
                        }
                        continue;
                    }
                    break;
                }
                if (success) {
                    Execution.updateThread(this::updatePanels);
                    OnlineManager.getInstance().setStayOnline(true);
                    loadProfileAssets(true);
                } else {
                    setPanelMessage("Cannot log in", OnlineManager.getInstance().getFailMessage());
                    OnlineManager.getInstance().setStayOnline(false);

                    if (OnlineManager.getInstance().getFailMessage().equals("Cannot connect to server")) {
                        Execution.mainThread(() -> {
                            snackbar.dismiss();
                            snackbar.setText("Cannot connect to server. Please check the following article for troubleshooting.");

                            snackbar.setAction("Check", (v) -> {
                                var intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://neroyuki.github.io/osudroid-guide/help/login_fail"));

                                GlobalManager.getInstance().getMainActivity().startActivity(intent);
                            });

                            snackbar.show();
                        });
                    }
                }
            }
        });
    }

    public void sendRecord(final BeatmapInfo beatmap, final StatisticV2 record, final SendingPanel panel, final String replayPath) {
        if (!OnlineManager.getInstance().isStayOnline())
            return;

        Debug.i("Sending score");

        final String recordData = record.compile();

        Execution.async(() -> {
            boolean success = false;
            synchronized (onlineMutex) {
                // Of the last failed attempt, as only the final outcome is logged.
                ScoreSubmissionFailReason failReason = null;
                Integer httpStatus = null;

                long lastAttemptTime = 0;

                for (int i = 0; i < attemptCount; i++) {
                    if (i > 0) {
                        long remainingTime = lastAttemptTime + minimumAttemptInterval - SystemClock.elapsedRealtime();

                        if (remainingTime > 0) {
                            SystemClock.sleep(remainingTime);
                        }
                    }

                    lastAttemptTime = SystemClock.elapsedRealtime();

                    if (!record.isScoreValid()) {
                        Debug.e("Detected illegal actions.");
                        failReason = ScoreSubmissionFailReason.InvalidScore;
                        httpStatus = null;
                        break;
                    }

                    // Only try again if the submission was never sent.
                    // This ensures we don't send twice.
                    boolean canRetry = false;

                    try {
                        success = OnlineManager.getInstance().sendRecord(beatmap, recordData, replayPath);
                    } catch (OnlineManager.OnlineManagerException e) {
                        Debug.e("Score submission error: " + e.getMessage());
                        success = false;
                        canRetry = e.getCause() instanceof PostBuilder.RequestException requestException
                            && requestException.wasNotSent();

                        if (OnlineManager.getInstance().getSubmissionFailReason() == ScoreSubmissionFailReason.SigningFailed) {
                            events.recordSubmissionException(e);
                        }
                    }

                    if (success) {
                        // Log before showing the panel so that an error there does not discard the event.
                        events.logSubmissionSucceeded();
                        Execution.updateThread(this::updatePanels);
                        OnlineManager mgr = OnlineManager.getInstance();
                        panel.show(mgr.getMapRank(), mgr.getRank(), mgr.getScore(), mgr.getAccuracy(), mgr.getPP());
                        break;
                    }

                    failReason = OnlineManager.getInstance().getSubmissionFailReason();
                    httpStatus = OnlineManager.getInstance().getSubmissionHttpStatus();

                    if (!OnlineManager.getInstance().getFailMessage().isEmpty()) {
                        ToastLogger.showText(OnlineManager.getInstance().getFailMessage(), true);
                    }

                    if (!canRetry) {
                        break;
                    }
                }

                if (!success) {
                    if (failReason != null) {
                        events.logSubmissionFailed(failReason, httpStatus);
                    }

                    panel.setFail();
                }
            }
        });
    }

    public synchronized void loadProfileAssets(final boolean both) {
        if (!OnlineManager.getInstance().isStayOnline()) return;
        final String avatarUrl = OnlineManager.getInstance().getAvatarURL();
        final String profileBannerUrl = OnlineManager.getInstance().getProfileBannerURL();
        if ((avatarUrl == null || avatarUrl.isEmpty())
                && (profileBannerUrl == null || profileBannerUrl.isEmpty()))
            return;

        // A job that replaces one for both panels must update both, or the first panel keeps no avatar.
        final boolean updateBoth = both || (profileAssetsJob != null && profileAssetsJob.isActive() && profileAssetsForBoth);
        profileAssetsForBoth = updateBoth;

        if (profileAssetsJob != null) {
            profileAssetsJob.cancel(new CancellationException("Profile asset loading cancelled"));
        }

        profileAssetsJob = Execution.async((scope) -> {
            synchronized (onlineMutex) {
                avatarLoaded = avatarUrl != null
                        && !avatarUrl.isEmpty()
                        && OnlineManager.getInstance().loadAvatarToTextureManager();
                if (profileBannerUrl != null && !profileBannerUrl.isEmpty()) {
                    OnlineManager.getInstance().loadProfileBannerToTextureManager();
                }
                JobKt.ensureActive(scope.getCoroutineContext());

                Execution.updateThread(() -> {
                    if (updateBoth)
                        updatePanelProfiles();
                    else if (secondPanel != null)
                        secondPanel.setProfile(avatarLoaded ? avatarUrl : null);
                });
            }
        });
    }

    public boolean isAvatarLoaded() {
        return avatarLoaded;
    }
}
