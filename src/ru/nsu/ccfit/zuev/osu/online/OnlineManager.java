package ru.nsu.ccfit.zuev.osu.online;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Base64;

import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.crashlytics.FirebaseCrashlytics;

import com.osudroid.BuildSettings;
import com.osudroid.analytics.ScoreSubmissionFailReason;
import com.osudroid.analytics.ScoreSubmissionReasonsKt;
import com.osudroid.data.BeatmapInfo;
import com.osudroid.online.AttestationDiagnostics;
import com.osudroid.online.AttestationState;
import com.osudroid.online.HardwareAttestationManager;
import com.osudroid.online.LoginRetryAction;
import com.osudroid.online.LoginRetryBudget;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;

import okhttp3.Request;
import okhttp3.RequestBody;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.helper.FileUtils;
import org.json.JSONException;
import org.json.JSONObject;
import ru.nsu.ccfit.zuev.osu.*;
import ru.nsu.ccfit.zuev.osu.helper.MD5Calculator;
import ru.nsu.ccfit.zuev.osu.online.PostBuilder.RequestException;
import ru.nsu.ccfit.zuev.osu.scoring.BeatmapLeaderboardScoringMode;

public class OnlineManager {
    public static final String hostname = "osudroid.moe";
    public static final String endpoint = "https://" + hostname + "/api/";
    public static final String updateEndpoint = endpoint + "update.php?lang=";
    public static final String attestationChallengeEndpoint = endpoint + "attestation_challenge.php";
    public static final String defaultAvatarURL = getAvatarURL(0);
    public static final String profileBannerEndpoint = "https://" + hostname + "/user/banner/";
    private static final String onlineVersion = "69";

    public static final OkHttpClient client = new OkHttpClient();

    /**
     * The client used for score submission, which waits longer for a response than {@link #client}.
     */
    private static final OkHttpClient submissionClient = client.newBuilder()
        .readTimeout(30, TimeUnit.SECONDS)
        .build();

    private static OnlineManager instance = null;
    private String failMessage = "";

    /**
     * The third line of the last refused response, which may be a login retry hint, or {@code null} if there was none.
     */
    private String failHint = null;

    private ScoreSubmissionFailReason submissionFailReason = null;
    private Integer submissionHttpStatus = null;

    private boolean stayOnline = true;
    private String ssid = "";
    private long userId = -1L;

    private String username = "";
    private String password = "";
    private String deviceID = "";
    private long rank = 0;
    private long score = 0;
    private float accuracy = 0;
    private float pp = 0;
    private String avatarURL = "";
    private String profileBannerURL = "";
    private int mapRank;

    public static OnlineManager getInstance() {
        if (instance == null) {
            instance = new OnlineManager();
        }
        return instance;
    }

    public static String getReplayURL(int playID) {
        return switch (Config.getBeatmapLeaderboardScoringMode()) {
            case SCORE -> endpoint + "upload/" + playID + ".odr";
            case PP -> endpoint + "bestpp/" + playID + ".odr";
        };
    }

    public static String getAvatarURL(long userId) {
        return "https://" + hostname + "/user/avatar/" + userId + ".png";
    }

    public static String getProfileBannerURL(long userId) {
        return profileBannerEndpoint + userId + ".png";
    }

    public void init() {
        this.stayOnline = Config.isStayOnline();
        this.username = Config.getOnlineUsername();
        this.password = Config.getOnlinePassword();
        this.deviceID = Config.getOnlineDeviceID();
    }

    private ArrayList<String> sendRequest(PostBuilder post, String url) throws OnlineManagerException {
        ArrayList<String> response;
        try {
            response = post.requestWithAttempts(url, 3);
        } catch (RequestException e) {
            Log.e("OnlineManager", e.getMessage(), e);
            failMessage = "Cannot connect to server";
            throw new OnlineManagerException("Cannot connect to server", e);
        }

        return handleResponse(response);
    }

    /**
     * Sends a request once, without sending it again on failure.
     *
     * @param post The request to send.
     * @param url The URL to send the request to.
     * @param httpClient The client to send the request with.
     * @return The response lines, or {@code null} if the request was answered with a failure.
     * @throws OnlineManagerException If the request could not be completed.
     */
    private ArrayList<String> sendRequestOnce(PostBuilder post, String url, OkHttpClient httpClient) throws OnlineManagerException {
        ArrayList<String> response;

        try {
            response = post.request(httpClient, url);
        } catch (RequestException e) {
            Log.e("OnlineManager", e.getMessage(), e);

            if (!(e.getCause() instanceof SocketTimeoutException)) {
                failMessage = "Cannot connect to server";
            } else if (e.wasNotSent()) {
                failMessage = "Timed out reaching the server";
            } else {
                failMessage = "Timed out waiting for a response";
            }

            throw new OnlineManagerException(failMessage, e);
        }

        return handleResponse(response);
    }

    private ArrayList<String> handleResponse(ArrayList<String> response) {
        failMessage = "";
        failHint = null;

        //TODO debug code
		/*Log.i("OnlineManager", "Received " + response.size() + " lines");
		for(String str: response)
		{
			Log.i("OnlineManager", str);
		}*/

        if (response.size() == 0 || response.get(0).length() == 0) {
            failMessage = "Got empty response";
            Log.i("OnlineManager", "Received empty response!");
            return null;
        }

        if (!response.get(0).equals("SUCCESS")) {
            Log.i("OnlineManager", "sendRequest response code:  " + response.get(0));
            if (response.size() >= 2) {
                failMessage = response.get(1);
            } else
                failMessage = "Unknown server error";
            if (response.size() >= 3) {
                failHint = response.get(2);
            }
            Log.i("OnlineManager", "Received fail: " + failMessage);
            return null;
        }


        return response;
    }

    public boolean logIn() throws OnlineManagerException {
        return logIn(username, password);
    }

    public boolean logIn(String username) throws OnlineManagerException {
        return logIn(username, password);
    }

    public synchronized boolean logIn(String username, String password) throws OnlineManagerException {
        this.username = username;
        this.password = password;

        if (username == null || username.trim().isEmpty() || password == null || password.trim().isEmpty()) {
            failMessage = "Username or password is empty";
            return false;
        }

        var retryBudget = new LoginRetryBudget(SystemClock.elapsedRealtime());
        // Whether the last refusal asked for this login to go on with a key that is not attested.
        boolean hintedFallback = false;

        while (true) {
            // A fallback key a refusal asked for must not be replaced by a new attested key.
            if (!hintedFallback && !prepareAttestationForLogin()) {
                return false;
            }

            PostBuilder post = createLoginPost();
            post.addParam("attestationAttempt", String.valueOf(retryBudget.startAttempt(SystemClock.elapsedRealtime())));
            var fallbackError = AttestationState.getFallbackError();

            if (fallbackError != null) {
                // Send the session key in place of an attestation chain.
                var publicKey = getFallbackPublicKey();

                if (publicKey == null) {
                    return false;
                }

                post.addParam("attestationError", fallbackError);
                post.addParam("sessionPublicKey", publicKey);
            } else {
                var chain = AttestationState.getAttestationChain();

                if (chain == null || chain.isEmpty()) {
                    failMessage = "Attestation failed";
                    return false;
                }

                post.addParam("attestationChain", chain);

                var token = AttestationState.consumePendingToken();

                if (token != null) {
                    post.addParam("attestationToken", token);
                }
            }

            ArrayList<String> response = sendRequest(post, endpoint + "login.php");

            if (response == null) {
                var retry = retryBudget.decideNext(failHint, failMessage, SystemClock.elapsedRealtime());

                if (retry == null) {
                    return false;
                }

                try {
                    Thread.sleep(retry.getDelayMs());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }

                AttestationState.clearSession();
                hintedFallback = retry.getAction() == LoginRetryAction.Fallback;

                if (hintedFallback && !useFallbackKey(AttestationDiagnostics.describeFailure("login", failMessage))) {
                    return false;
                }

                continue;
            }

            if (response.size() < 2) {
                failMessage = "Invalid server response";
                return false;
            }

            String[] params = response.get(1).split("\\s+");
            if (params.length < 6) {
                failMessage = "Invalid server response";
                return false;
            }
            userId = Long.parseLong(params[0]);
            ssid = params[1];
            rank = Integer.parseInt(params[2]);
            score = Long.parseLong(params[3]);
            pp = Float.parseFloat(params[4]);
            accuracy = Float.parseFloat(params[5]);
            this.username = params[6];
            if (params.length >= 8) {
                avatarURL = params[7];
            } else {
                avatarURL = "";
            }
            profileBannerURL = getProfileBannerURL(userId);

            Bundle bParams = new Bundle();
            bParams.putString(FirebaseAnalytics.Param.METHOD, "ingame");
            GlobalManager.getInstance().getMainActivity().getAnalytics().logEvent(FirebaseAnalytics.Event.LOGIN, bParams);

            AttestationState.setSessionAttestationReady(true);

            return true;
        }
    }

    private PostBuilder createLoginPost() {
        PostBuilder post = new URLEncodedPostBuilder();
        post.addParam("username", username);
        post.addParam("password", MD5Calculator.getStringMD5(password.trim() + "taikotaiko"));
        post.addParam("version", onlineVersion);
        AttestationDiagnostics.addDeviceParams(post);

        return post;
    }

    boolean tryToLogIn() throws OnlineManagerException {
        if (logIn(username, password) == false) {
            stayOnline = false;
            return false;
        }
        return true;
    }

    public boolean sendRecord(BeatmapInfo beatmap, String scoreData, String replayPath) throws OnlineManagerException {
        submissionFailReason = null;
        submissionHttpStatus = null;

        if (!ensureAttestationReady()) {
            submissionFailReason = ScoreSubmissionFailReason.AttestationNotReady;
            return false;
        }

        Log.i("OnlineManager", "Sending record...");

        File replayFile = new File(replayPath);
        if (!replayFile.exists()) {
            failMessage = "Replay file not found";
            Log.e("OnlineManager", "Replay file not found");
            submissionFailReason = ScoreSubmissionFailReason.ReplayMissing;
            return false;
        }

        var filename = beatmap.getFullBeatmapName().trim();
        var cs = String.valueOf(beatmap.getCircleSize());
        var ar = String.valueOf(beatmap.getApproachRate());
        var od = String.valueOf(beatmap.getOverallDifficulty());
        var hp = String.valueOf(beatmap.getHpDrainRate());
        var replayFileChecksum = FileUtils.getSHA256Checksum(replayFile);

        var post = new FormDataPostBuilder();
        post.addParam("userID", String.valueOf(userId));
        post.addParam("ssid", ssid);
        post.addParam("filename", filename);
        post.addParam("hash", beatmap.getMD5());
        post.addParam("data", scoreData);
        post.addParam("version", onlineVersion);

        post.addParam("cs", cs);
        post.addParam("ar", ar);
        post.addParam("od", od);
        post.addParam("hp", hp);

        MediaType replayMime = MediaType.parse("application/octet-stream");
        RequestBody replayFileBody = RequestBody.create(replayFile, replayMime);

        post.addParam("replayFile", replayFile.getName(), replayFileBody);
        post.addParam("replayFileChecksum", replayFileChecksum);

        // Must match the field order verified by the server in submit.php.
        var signPayload = String.join("|",
            String.valueOf(userId), ssid, filename, beatmap.getMD5(), scoreData, onlineVersion,
            cs, ar, od, hp, replayFileChecksum
        );

        try {
            if (!attachAttestationSignature(post, signPayload)) {
                submissionFailReason = ScoreSubmissionFailReason.SigningFailed;
                return false;
            }
        } catch (OnlineManagerException e) {
            submissionFailReason = ScoreSubmissionFailReason.SigningFailed;
            throw e;
        }

        ArrayList<String> response;

        try {
            response = sendRequestOnce(post, endpoint + "submit.php", submissionClient);
        } catch (OnlineManagerException e) {
            if (e.getCause() instanceof RequestException requestException) {
                submissionFailReason = ScoreSubmissionReasonsKt.resolveScoreSubmissionFailReason(requestException);
            }

            submissionHttpStatus = post.getLastHttpStatus();
            throw e;
        }

        submissionHttpStatus = post.getLastHttpStatus();

        if (response == null) {
            submissionFailReason = failMessage.equals("Got empty response")
                ? ScoreSubmissionFailReason.EmptyResponse
                : ScoreSubmissionFailReason.Rejected;

            return false;
        }

        if (failMessage.equals("Invalid record data")) {
            submissionFailReason = ScoreSubmissionFailReason.Rejected;
            return false;
        }

        if (response.size() < 2) {
            failMessage = "Invalid server response";
            submissionFailReason = ScoreSubmissionFailReason.InvalidResponse;
            return false;
        }

        String[] resp = response.get(1).split("\\s+");
        if (resp.length < 5) {
            failMessage = "Invalid server response";
            submissionFailReason = ScoreSubmissionFailReason.InvalidResponse;
            return false;
        }

        try {
            // Parse everything before assigning, so that an unreadable value leaves no partial update.
            var newRank = Integer.parseInt(resp[0]);
            var newScore = Long.parseLong(resp[1]);
            var newAccuracy = Float.parseFloat(resp[2]);
            var newMapRank = Integer.parseInt(resp[3]);
            var newPP = Float.parseFloat(resp[4]);

            rank = newRank;
            score = newScore;
            accuracy = newAccuracy;
            mapRank = newMapRank;
            pp = newPP;
        } catch (NumberFormatException e) {
            failMessage = "Invalid server response";
            submissionFailReason = ScoreSubmissionFailReason.InvalidResponse;
            return false;
        }

        return true;
    }

    public ArrayList<String> getTop(final String hash) throws OnlineManagerException {
        if (!ensureAttestationReady()) {
            return new ArrayList<>();
        }

        PostBuilder post = new URLEncodedPostBuilder();
        post.addParam("hash", hash);
        post.addParam("uid", String.valueOf(userId));
        post.addParam("ssid", ssid);

        if (Config.getBeatmapLeaderboardScoringMode() == BeatmapLeaderboardScoringMode.PP) {
            post.addParam("type", "pp");
        } else {
            post.addParam("type", "score");
        }

        if (!attachAttestationSignature(post, userId + "|" + ssid + "|" + hash)) {
            return new ArrayList<>();
        }

        ArrayList<String> response = sendRequest(post, endpoint + "getrank.php");

        if (response == null) {
            return new ArrayList<>();
        }

        response.remove(0);

        return response;
    }

    public RankedStatus getBeatmapStatus(String md5) throws OnlineManagerException {
        var builder = new Request.Builder().url("https://osu.direct/api/v2/md5/" + md5);
        var request = builder.build();

        try (var response = client.newCall(request).execute()) {
            if (response.isSuccessful() && response.body() != null) {
                var json = new JSONObject(response.body().string());
                return RankedStatus.valueOf(json.optInt("ranked"));
            }
        } catch (final IOException e) {
            Log.e("OnlineManager", "getBeatmapStatus IOException " + e.getMessage(), e);
        } catch (final JSONException e) {
            Log.e("OnlineManager", "getBeatmapStatus JSONException " + e.getMessage(), e);
        } catch (final IllegalArgumentException e) {
            Log.e("OnlineManager", "getBeatmapStatus IllegalArgumentException " + e.getMessage(), e);
        }

        return null;
    }

    public boolean loadAvatarToTextureManager() {
        return loadAvatarToTextureManager(avatarURL);
    }

    public boolean loadProfileBannerToTextureManager() {
        return loadProfileBannerToTextureManager(profileBannerURL);
    }

    public boolean loadAvatarToTextureManager(String avatarURL) {
        if (avatarURL == null || avatarURL.isEmpty()) return false;

        String filename = MD5Calculator.getStringMD5(avatarURL);
        Log.i("OnlineManager", "Loading avatar from " + avatarURL);
        Log.i("OnlineManager", "filename = " + filename);
        File picfile = new File(Config.getCachePath(), filename);
        OnlineFileOperator.downloadFile(avatarURL, picfile.getAbsolutePath(), true);

        var bitmap = loadFileToBitmap(picfile);
        int imageWidth = 0, imageHeight = 0;

        if (bitmap != null) {
            imageWidth = bitmap.getWidth();
            imageHeight = bitmap.getHeight();
        }

        if (imageWidth * imageHeight > 0) {
            // Avatar has been cached locally
            ResourceManager.getInstance().loadHighQualityFile(filename, picfile);
            if (ResourceManager.getInstance().getAvatarTextureIfLoaded(avatarURL) != null) {
                return true;
            }
        } else {
            // Avatar not found, download the default avatar
            String defaultAvatarFilename = MD5Calculator.getStringMD5(defaultAvatarURL);
            File avatarFile = new File(Config.getCachePath(), defaultAvatarFilename);
            OnlineFileOperator.downloadFile(defaultAvatarURL, avatarFile.getAbsolutePath());

            bitmap = loadFileToBitmap(avatarFile);
            if (bitmap != null) {
                imageWidth = bitmap.getWidth();
                imageHeight = bitmap.getHeight();
            }

            if (imageWidth * imageHeight > 0) {
                //Avatar has been cached locally
                ResourceManager.getInstance().loadHighQualityFile(defaultAvatarFilename, avatarFile);
                if (ResourceManager.getInstance().getAvatarTextureIfLoaded(defaultAvatarURL) != null) {
                    return true;
                }
            }
        }

        Log.i("OnlineManager", "Success!");
        return false;
    }

    public boolean loadProfileBannerToTextureManager(String bannerURL) {
        if (bannerURL == null || bannerURL.isEmpty()) return false;

        if (ResourceManager.getInstance().getProfileBannerTextureIfLoaded(bannerURL) != null) {
            return true;
        }

        String filename = MD5Calculator.getStringMD5(bannerURL);
        Log.i("OnlineManager", "Loading profile banner from " + bannerURL);
        File bannerFile = new File(Config.getCachePath(), filename);
        OnlineFileOperator.downloadFile(bannerURL, bannerFile.getAbsolutePath(), true);

        var bitmap = loadFileToBitmap(bannerFile);
        int imageWidth = 0, imageHeight = 0;

        if (bitmap != null) {
            imageWidth = bitmap.getWidth();
            imageHeight = bitmap.getHeight();
        }

        if (imageWidth * imageHeight <= 0) {
            return false;
        }

        ResourceManager.getInstance().loadHighQualityFile(filename, bannerFile);
        return ResourceManager.getInstance().getProfileBannerTextureIfLoaded(bannerURL) != null;
    }

    private Bitmap loadFileToBitmap(File file) {
        if (!file.exists()) {
            return null;
        }

        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            return BitmapFactory.decodeFile(file.getPath());
        } catch (NullPointerException e) {
            return null;
        }
    }

    public String getScorePack(int playid) throws OnlineManagerException {
        if (!ensureAttestationReady()) {
            return "";
        }

        PostBuilder post = new URLEncodedPostBuilder();
        post.addParam("playID", String.valueOf(playid));
        post.addParam("uid", String.valueOf(userId));
        post.addParam("ssid", ssid);

        if (Config.getBeatmapLeaderboardScoringMode() == BeatmapLeaderboardScoringMode.PP) {
            post.addParam("type", "pp");
        } else {
            post.addParam("type", "score");
        }

        if (!attachAttestationSignature(post, userId + "|" + ssid + "|" + playid)) {
            return "";
        }

        ArrayList<String> response = sendRequest(post, endpoint + "gettop.php");

        if (response == null || response.size() < 2) {
            return "";
        }

        return response.get(1);
    }

    private boolean prepareAttestationForLogin() throws OnlineManagerException {
        if (BuildSettings.getDEBUG_SKIP_ATTESTATION()) {
            AttestationState.setAttestationChain(BuildSettings.getDEBUG_ATTESTATION_SIGN());
            // Login requires a token to be present, but we can send a dummy one.
            AttestationState.setPendingToken("debug_bypass_token");
            return true;
        }

        // Reuse key whenever possible.
        if (AttestationState.isKeyValid() &&
                AttestationState.getAttestationChain() != null &&
                AttestationState.getPendingToken() != null) {
            return true;
        }

        // The pending token (if any) belongs to whatever challenge is currently baked into the
        // cached key's attestation chain. A freshly fetched challenge cannot be paired with that
        // chain, so the key must always be regenerated alongside a new challenge.
        AttestationState.clearSession();
        var challengeError = fetchAttestationChallenge();
        var challenge = AttestationState.getPendingChallenge();

        if (challenge == null || challenge.length == 0) {
            if (challengeError != null) {
                return useFallbackKey(AttestationDiagnostics.describeFailure("challenge", challengeError));
            }

            // Nothing came back, or only a retryable status twice, so the login is not started.
            failMessage = "Cannot obtain attestation challenge";
            return false;
        }

        try {
            HardwareAttestationManager.generateKeyPair(challenge);
            var chain = HardwareAttestationManager.getAttestationChainPem();

            if (chain == null || chain.isEmpty()) {
                return useFallbackKey(AttestationDiagnostics.describeFailure("chain", "empty"));
            }

            AttestationState.setAttestationChain(chain);
            return AttestationState.getPendingToken() != null;
        } catch (Exception e) {
            // The log stays on the device, so record the raw cause (e.g. a
            // Keystore/RKP failure) to Crashlytics to get visibility into why real devices
            // fail attestation key generation.
            FirebaseCrashlytics.getInstance().recordException(e);

            return useFallbackKey(AttestationDiagnostics.describeFailure("keygen", e));
        }
    }

    /**
     * Switches this login to an unattested session key, so that the login still goes ahead
     * and carries the reason attestation failed.
     *
     * @param error The description of why attestation failed.
     * @return Whether a fallback key is ready.
     */
    private boolean useFallbackKey(String error) {
        try {
            AttestationState.setFallbackError(error);
            HardwareAttestationManager.generateFallbackKeyPair();

            return true;
        } catch (Exception e) {
            AttestationState.setFallbackError(null);
            failMessage = "Hardware attestation failed";
            FirebaseCrashlytics.getInstance().recordException(e);

            return false;
        }
    }

    /**
     * Obtains the fallback key to send with a login.
     *
     * @return The key as PEM, or {@code null} if it is not available, in which case {@link #failMessage} is set.
     */
    private String getFallbackPublicKey() {
        try {
            var publicKey = HardwareAttestationManager.getPublicKeyPem();

            if (publicKey == null || publicKey.isEmpty()) {
                failMessage = "Hardware attestation failed";
                return null;
            }

            return publicKey;
        } catch (Exception e) {
            failMessage = "Hardware attestation failed";
            FirebaseCrashlytics.getInstance().recordException(e);

            return null;
        }
    }

    /**
     * Requests an attestation challenge, asking a second time if the first answer is a 5xx status or 429.
     *
     * @return Why no usable challenge came back. This is {@code null} if one did, and also if the request
     * could not be answered (unreachable, or still a 5xx status or 429 on the second try). The caller
     * treats the latter like a missing connection and does not start a login without attestation.
     */
    private String fetchAttestationChallenge() {
        var request = new Request.Builder().url(attestationChallengeEndpoint).get().build();

        for (int attempt = 0; attempt < 2; attempt++) {
            try (var response = client.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    if (AttestationDiagnostics.isTransientHttpStatus(response.code())) {
                        continue;
                    }

                    return "HTTP " + response.code();
                }

                var body = response.body().string();
                var json = new JSONObject(body);

                var challengeBase64 = json.optString("challenge");
                var token = json.optString("token");

                if (challengeBase64.isEmpty() || token.isEmpty()) {
                    return "Invalid attestation challenge response";
                }

                AttestationState.setPendingChallenge(Base64.decode(challengeBase64, Base64.DEFAULT));
                AttestationState.setPendingToken(token);

                return null;
            } catch (IOException e) {
                Log.e("OnlineManager", "fetchAttestationChallenge " + e.getMessage(), e);

                return null;
            } catch (Exception e) {
                Log.e("OnlineManager", "fetchAttestationChallenge " + e.getMessage(), e);

                return e.toString();
            }
        }

        return null;
    }

    private boolean ensureAttestationReady() {
        if (AttestationState.getSessionAttestationReady()) {
            return true;
        }

        failMessage = "Attestation required";
        return false;
    }

    private boolean attachAttestationSignature(PostBuilder post, String payload) throws OnlineManagerException {
        if (BuildSettings.getDEBUG_SKIP_ATTESTATION()) {
            post.addParam("sign", BuildSettings.getDEBUG_ATTESTATION_SIGN());
            return true;
        }

        try {
            String signature = HardwareAttestationManager.signToBase64(payload);

            if (signature == null || signature.isEmpty()) {
                failMessage = "Cannot sign with hardware key";
                return false;
            }

            post.addParam("sign", signature);

            return true;
        } catch (Exception e) {
            failMessage = "Hardware signing failed";
            throw new OnlineManagerException("Hardware signing failed", e);
        }
    }

    /**
     * Why the last {@link #sendRecord} call failed, or {@code null} if it did not.
     */
    public ScoreSubmissionFailReason getSubmissionFailReason() {
        return submissionFailReason;
    }

    /**
     * The HTTP status of the response to the last {@link #sendRecord} call, or {@code null} if there was none.
     */
    public Integer getSubmissionHttpStatus() {
        return submissionHttpStatus;
    }

    public String getFailMessage() {
        return failMessage;
    }

    public long getRank() {
        return rank;
    }

    public long getScore() {
        return score;
    }

    public float getPP() {
        return pp;
    }

    public float getAccuracy() {
        return accuracy;
    }

    public String getAvatarURL() {
        return avatarURL;
    }

    public String getProfileBannerURL() {
        return profileBannerURL;
    }

    public String getUsername() {
        return username;
    }

    public long getUserId() {
        return userId;
    }

    public String getSessionId() {
        return ssid;
    }

    public String getPassword() {
        return password;
    }

    public String getDeviceID() {
        return deviceID;
    }

    public boolean isStayOnline() {
        return stayOnline;
    }

    public void setStayOnline(boolean stayOnline) {
        this.stayOnline = stayOnline;
    }

    public int getMapRank() {
        return mapRank;
    }

    public static class OnlineManagerException extends Exception {
        private static final long serialVersionUID = -5703212596292949401L;

        public OnlineManagerException(final String message, final Throwable cause) {
            super(message, cause);
        }

        public OnlineManagerException(final String message) {
            super(message);
        }
    }

}