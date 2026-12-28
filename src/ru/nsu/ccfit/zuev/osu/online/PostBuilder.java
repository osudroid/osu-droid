package ru.nsu.ccfit.zuev.osu.online;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.Request;

import android.util.Log;

import okio.BufferedSink;

import ru.nsu.ccfit.zuev.osuplus.BuildConfig;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Serial;
import java.io.StringReader;
import java.net.UnknownHostException;
import java.util.ArrayList;

public abstract class PostBuilder {
    private Integer lastHttpStatus;

    /**
     * The HTTP status of the last request's response, or {@code null} if it got no response.
     */
    public Integer getLastHttpStatus() {
        return lastHttpStatus;
    }

    public void addParam(final String key, final String value) {
        addParamInternal(key, value);
    }

    public ArrayList<String> requestWithAttempts(final String scriptUrl, int attempts) throws RequestException {
        ArrayList<String> response = null;

        for (int i = 0; i < attempts; i++) {
            try {
                response = request(OnlineManager.client, scriptUrl);
            } catch (RequestException e) {
                if (e.getCause() instanceof UnknownHostException) {
                    Log.e("PostBuilder", "Cannot resolve server name");
                    break;
                }
                Log.e("PostBuilder", "Received error, continuing... ", e);
                response = null;
            }

            if (response == null || response.isEmpty() || response.get(0).isEmpty()
                    || !(response.get(0).equals("FAIL") || response.get(0).equals("SUCCESS"))) {
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException ignored) {
                }
                continue;
            }
            break;
        }

        if (response == null) response = new ArrayList<>();

        if (response.isEmpty()) {
            response.add("");
        }
        return response;
    }

    /**
     * Sends a request once.
     *
     * @param client The client to send the request with.
     * @param scriptUrl The URL to send the request to.
     * @return The lines of the response body, or an empty line if the response was not successful.
     * @throws RequestException If the request could not be completed, such as when the connection fails or times out.
     */
    public ArrayList<String> request(final OkHttpClient client, final String scriptUrl) throws RequestException {
        ArrayList<String> response = new ArrayList<>();
        lastHttpStatus = null;
        var body = new TrackedRequestBody(getRequestBody());

        Request request = new Request.Builder()
            .url(scriptUrl)
            .post(body)
            .build();

        try (Response resp = client.newCall(request).execute()) {
            lastHttpStatus = resp.code();

            if (resp.isSuccessful() && resp.body() != null) {
                // Only in debug builds: a response can hold what identifies the player's session.
                if (BuildConfig.DEBUG) {
                    Log.i("PostBuilder", "request url=" + scriptUrl);
                    Log.i("PostBuilder", "request --------Content---------");
                }
                String line;
                BufferedReader reader = new BufferedReader(new StringReader(resp.body().string()));
                while ((line = reader.readLine()) != null) {
                    if (BuildConfig.DEBUG) {
                        Log.i("PostBuilder", String.format("request [%d]: %s", response.size(), line));
                    }
                    response.add(line);
                }
                if (BuildConfig.DEBUG) {
                    Log.i("PostBuilder", "request url=" + scriptUrl);
                    Log.i("PostBuilder", "request -----End of content-----");
                }
            }
        } catch (IOException e) {
            throw new RequestException(e, !body.wasWritten);
        } catch (Exception e) {
            Log.e("PostBuilder", e.getMessage(), e);
        }

        if (response.isEmpty()) {
            response.add("");
        }
        return response;
    }

    protected abstract void addParamInternal(final String key, final String value);

    protected abstract RequestBody getRequestBody();

    /**
     * A request body that remembers whether it was ever written completely.
     */
    private static class TrackedRequestBody extends RequestBody {
        private final RequestBody body;

        // Stays true if the client sends the request again by itself, since the first one may have arrived.
        private volatile boolean wasWritten = false;

        private TrackedRequestBody(final RequestBody body) {
            this.body = body;
        }

        @Nullable
        @Override
        public MediaType contentType() {
            return body.contentType();
        }

        @Override
        public long contentLength() throws IOException {
            return body.contentLength();
        }

        @Override
        public boolean isOneShot() {
            return body.isOneShot();
        }

        @Override
        public void writeTo(@NonNull final BufferedSink sink) throws IOException {
            body.writeTo(sink);
            wasWritten = true;
        }
    }

    public static class RequestException extends Exception {
        @Serial
        private static final long serialVersionUID = 671773899432746143L;

        private final boolean wasNotSent;

        public RequestException(final Throwable cause, final boolean wasNotSent) {
            super(cause);
            this.wasNotSent = wasNotSent;
        }

        /**
         * Whether the request failed before it could be sent completely, so sending it again cannot repeat it.
         */
        public boolean wasNotSent() {
            return wasNotSent;
        }
    }
}
