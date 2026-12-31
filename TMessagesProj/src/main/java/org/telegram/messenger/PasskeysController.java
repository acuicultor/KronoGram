package org.telegram.messenger;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Build;
import android.os.CancellationSignal;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.credentials.CreatePublicKeyCredentialRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.GetPublicKeyCredentialOption;
import androidx.credentials.exceptions.CreateCredentialCancellationException;
import androidx.credentials.exceptions.CreateCredentialInterruptedException;
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.GetCredentialInterruptedException;
import androidx.credentials.exceptions.NoCredentialException;

import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import kotlin.Result;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;

public class PasskeysController {

    private static boolean isContextValidForDialog(Context context) {
        if (context == null) {
            return false;
        }
        Activity activity = AndroidUtilities.findActivity(context);
        return activity == null || (!activity.isFinishing() && !activity.isDestroyed());
    }

    @RequiresApi(api = 28)
    public static void create(Context context, int currentAccount, Utilities.Callback2<TLGen_Passkey, String> done) {
        if (!BuildVars.SUPPORTS_PASSKEYS || context == null) return;

        final CredentialManager credentialManager = CredentialManager.create(context);
        final AlertDialog progressDialog = isContextValidForDialog(context)
            ? new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER)
            : null;
        if (progressDialog != null) {
            progressDialog.showDelayed(500);
        }

        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(
            new TLMethod_account_initPasskeyRegistration(),
            AndroidUtilities::runOnUIThread,
            (res, err) -> {
                if (progressDialog != null) {
                    progressDialog.dismiss();
                }
                if (err != null) {
                    done.run(null, err.text);
                    return;
                }

                final String requestJson;
                final String rpId;
                final byte[] clientDataHash;
                final String clientDataJSON;
                try {
                    final JSONObject obj = new JSONObject(res.options.data);
                    final JSONObject publicKeyObj = obj.getJSONObject("publicKey");
                    requestJson = publicKeyObj.toString();

                    final JSONObject rpObj = publicKeyObj.getJSONObject("rp");
                    rpId = "https://" + rpObj.getString("id");
                    String challenge = publicKeyObj.getString("challenge");
                    clientDataJSON = generateClientDataJSONRaw(false, challenge, rpId);
                    clientDataHash = computeClientDataHash(clientDataJSON);
                } catch (Exception e) {
                    FileLog.e(e);
                    done.run(null, e.getMessage());
                    return;
                }

                createWithOriginFallback(context, currentAccount, credentialManager, requestJson, clientDataHash, clientDataJSON, rpId, true, done);
            }
        );
    }

    @RequiresApi(api = 28)
    private static void createWithOriginFallback(
        Context context,
        int currentAccount,
        CredentialManager credentialManager,
        String requestJson,
        byte[] clientDataHash,
        String clientDataJSON,
        String rpId,
        boolean allowOriginFallback,
        Utilities.Callback2<TLGen_Passkey, String> done
    ) {
        final CreatePublicKeyCredentialRequest credentialRequest =
            new CreatePublicKeyCredentialRequest(requestJson, clientDataHash, false, allowOriginFallback ? rpId : null);

        try {
            credentialManager.createCredential(context, credentialRequest, ktxCallback((res2, err2) -> {
                if (allowOriginFallback && (err2 instanceof SecurityException || (err2 != null && err2.getCause() instanceof SecurityException))) {
                    AndroidUtilities.runOnUIThread(() ->
                        createWithOriginFallback(context, currentAccount, credentialManager, requestJson, clientDataHash, clientDataJSON, rpId, false, done)
                    );
                    return;
                }
                if (err2 instanceof CreateCredentialCancellationException || err2 instanceof CreateCredentialInterruptedException) {
                    AndroidUtilities.runOnUIThread(() -> {
                        done.run(null, "CANCELLED");
                    });
                    return;
                } else if (err2 instanceof CreateCredentialNoCreateOptionException) {
                    AndroidUtilities.runOnUIThread(() -> {
                        done.run(null, "EMPTY");
                    });
                    return;
                } else if (err2 != null) {
                    FileLog.e(err2);
                    AndroidUtilities.runOnUIThread(() -> {
                        done.run(null, err2.getMessage());
                    });
                    return;
                }

                final TLMethod_account_registerPasskey req2 = new TLMethod_account_registerPasskey();

                try {
                    final String responseJson = res2.getData().getString("androidx.credentials.BUNDLE_KEY_REGISTRATION_RESPONSE_JSON");
                    if (responseJson == null) {
                        throw new IllegalStateException("Missing registration response JSON");
                    }
                    final JSONObject json = new JSONObject(responseJson);

                    req2.credential = new TLGen_InputPasskeyCredential();
                    req2.credential.id = json.getString("id");
                    req2.credential.raw_id = json.getString("rawId");

                    final JSONObject response = json.getJSONObject("response");
                    final TLGen_InputPasskeyResponse_inputPasskeyResponseRegister passkeyResponse = new TLGen_InputPasskeyResponse_inputPasskeyResponseRegister();
                    passkeyResponse.client_data = new TLGen_DataJSON();
                    passkeyResponse.client_data.data = clientDataJSON;
                    passkeyResponse.attestation_object = Base64.decode(response.getString("attestationObject"), Base64.URL_SAFE);

                    if (passkeyResponse.attestation_object.length >= 67 + 16) {
                        FileLog.d("AAGUID: " + bytesToHex(Arrays.copyOfRange(passkeyResponse.attestation_object, 67, 67 + 16)));
                    }

                    req2.credential.response = passkeyResponse;
                } catch (Exception e) {
                    FileLog.e(e);
                    AndroidUtilities.runOnUIThread(() -> {
                        done.run(null, e.getMessage());
                    });
                    return;
                }

                AndroidUtilities.runOnUIThread(() -> {
                    final AlertDialog progressDialog2 = isContextValidForDialog(context)
                        ? new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER)
                        : null;
                    if (progressDialog2 != null) {
                        progressDialog2.showDelayed(500);
                    }

                    final int requestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req2, AndroidUtilities::runOnUIThread, (passkey, err3) -> {
                        if (progressDialog2 != null) {
                            progressDialog2.dismiss();
                        }
                        if (err3 != null) {
                            done.run(null, err3.text);
                        } else {
                            done.run(passkey, null);
                        }
                    });
                    if (progressDialog2 != null) {
                        progressDialog2.setOnCancelListener(d -> {
                            ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
                            done.run(null, "CANCELLED");
                        });
                    }
                });
            }));
        } catch (SecurityException e) {
            if (allowOriginFallback) {
                createWithOriginFallback(context, currentAccount, credentialManager, requestJson, clientDataHash, clientDataJSON, rpId, false, done);
            } else {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> done.run(null, e.getMessage()));
            }
        } catch (Exception e) {
            FileLog.e(e);
            AndroidUtilities.runOnUIThread(() -> {
                done.run(null, e.getMessage());
            });
        }
    }

    @RequiresApi(api = 28)
    public static Runnable login(Context context, int currentAccount, boolean clickedButton, Utilities.Callback3<Long, TLGen_auth_Authorization, String> done) {
        if (!BuildVars.SUPPORTS_PASSKEYS) return null;

        final CredentialManager credentialManager = CredentialManager.create(context);

        final boolean[] cancelled = new boolean[1];
        final Runnable[] cancel = new Runnable[1];

        final TLMethod_auth_initPasskeyLogin req = new TLMethod_auth_initPasskeyLogin();
        req.api_id = BuildVars.APP_ID;
        req.api_hash = BuildVars.APP_HASH;
        final int requestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            if (cancelled[0]) return;
            if (err != null) {
                done.run(0L, null, err.text);
                return;
            }

            final String requestJson;
            final String rpId;
            final byte[] clientDataHash;
            final String clientDataJSON;
            try {
                final JSONObject obj = new JSONObject(res.options.data);
                final JSONObject publicKeyObj = obj.getJSONObject("publicKey");
                requestJson = publicKeyObj.toString();

                rpId = "https://" + publicKeyObj.getString("rpId");
                String challenge = publicKeyObj.getString("challenge");
                clientDataJSON = generateClientDataJSONRaw(true, challenge, rpId);
                clientDataHash = computeClientDataHash(clientDataJSON);
            } catch (Exception e) {
                FileLog.e(e);
                done.run(0L, null, e.getMessage());
                return;
            }

            requestPasskeyLoginCredential(
                context,
                currentAccount,
                clickedButton,
                credentialManager,
                requestJson,
                clientDataHash,
                clientDataJSON,
                rpId,
                true,
                cancelled,
                cancel,
                done
            );

        }, ConnectionsManager.RequestFlagWithoutLogin);

        cancel[0] = () -> ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);

        return () -> {
            cancelled[0] = true;
            if (cancel[0] != null) {
                cancel[0].run();
            }
        };
    }

    @RequiresApi(api = 28)
    private static void requestPasskeyLoginCredential(
        Context context,
        int currentAccount,
        boolean clickedButton,
        CredentialManager credentialManager,
        String requestJson,
        byte[] clientDataHash,
        String clientDataJSON,
        String rpId,
        boolean useOrigin,
        boolean[] cancelled,
        Runnable[] cancel,
        Utilities.Callback3<Long, TLGen_auth_Authorization, String> done
    ) {
        if (cancelled[0]) {
            return;
        }
        final GetPublicKeyCredentialOption passkeyOption = new GetPublicKeyCredentialOption(requestJson, clientDataHash);
        final GetCredentialRequest.Builder builder = new GetCredentialRequest.Builder()
            .addCredentialOption(passkeyOption)
            .setPreferImmediatelyAvailableCredentials(!clickedButton);
        if (useOrigin) {
            builder.setOrigin(rpId);
        }
        final GetCredentialRequest request = builder.build();

        try {
            final CancellationSignal cancellationSignal = new CancellationSignal();
            cancel[0] = cancellationSignal::cancel;
            credentialManager.getCredentialAsync(context, request, cancellationSignal, context.getMainExecutor(), new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                @Override
                public void onResult(GetCredentialResponse res2) {
                    if (cancelled[0]) {
                        return;
                    }
                    final Credential credential = res2.getCredential();

                    final int datacenterId;
                    final long userId;

                    final TLMethod_auth_finishPasskeyLogin req2 = new TLMethod_auth_finishPasskeyLogin();
                    req2.credential = new TLGen_InputPasskeyCredential();

                    try {
                        final String responseJson = credential.getData().getString("androidx.credentials.BUNDLE_KEY_AUTHENTICATION_RESPONSE_JSON");
                        if (responseJson == null) {
                            throw new IllegalStateException("Missing authentication response JSON");
                        }
                        final JSONObject json = new JSONObject(responseJson);

                        req2.credential.id = json.getString("id");
                        req2.credential.raw_id = json.getString("rawId");

                        final JSONObject response = json.getJSONObject("response");
                        final TLGen_InputPasskeyResponse_inputPasskeyResponseLogin passkeyResponse = new TLGen_InputPasskeyResponse_inputPasskeyResponseLogin();
                        passkeyResponse.client_data = new TLGen_DataJSON();
                        passkeyResponse.client_data.data = clientDataJSON;

                        passkeyResponse.authenticator_data = Base64.decode(response.getString("authenticatorData"), Base64.URL_SAFE);
                        passkeyResponse.signature = Base64.decode(response.getString("signature"), Base64.URL_SAFE);
                        passkeyResponse.user_handle = new String(Base64.decode(response.getString("userHandle"), Base64.URL_SAFE), StandardCharsets.UTF_8);

                        final String[] userHandleParts = passkeyResponse.user_handle.split(":");
                        if (userHandleParts.length < 2) {
                            throw new IllegalArgumentException("Malformed passkey user handle");
                        }
                        datacenterId = Integer.parseInt(userHandleParts[0]);
                        userId = Long.parseLong(userHandleParts[1]);

                        req2.credential.response = passkeyResponse;

                    } catch (Exception e) {
                        FileLog.e(e);
                        done.run(0L, null, e.getMessage());
                        return;
                    }

                    final AlertDialog progressDialog = isContextValidForDialog(context)
                        ? new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER)
                        : null;
                    if (progressDialog != null) {
                        progressDialog.showDelayed(500);
                    }

                    if (datacenterId != ConnectionsManager.getInstance(currentAccount).getCurrentDatacenterId()) {
                        final int from_dc_id = ConnectionsManager.getInstance(currentAccount).getCurrentDatacenterId();
                        final long from_auth_key_id = ConnectionsManager.getInstance(currentAccount).getCurrentAuthKeyId();

                        ConnectionsManager.getInstance(currentAccount).setDefaultDatacenterId(datacenterId);

                        req2.flags |= TLObject.FLAG_0;
                        req2.from_dc_id = from_dc_id;
                        req2.from_auth_key_id = from_auth_key_id;
                    }

                    final int finishRequestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req2, AndroidUtilities::runOnUIThread, (auth, err3) -> {
                        if (progressDialog != null) {
                            progressDialog.dismiss();
                        }
                        if (cancelled[0]) {
                            return;
                        }
                        if (err3 != null) {
                            done.run(userId, null, err3.text);
                        } else {
                            done.run(userId, auth, null);
                        }
                    }, datacenterId, ConnectionsManager.RequestFlagWithoutLogin | ConnectionsManager.RequestFlagInvokeAfter);

                    cancel[0] = () -> {
                        ConnectionsManager.getInstance(currentAccount).cancelRequest(finishRequestId, true);
                        if (progressDialog != null) {
                            progressDialog.dismiss();
                        }
                    };

                    if (progressDialog != null) {
                        progressDialog.setOnCancelListener(d -> {
                            cancelled[0] = true;
                            ConnectionsManager.getInstance(currentAccount).cancelRequest(finishRequestId, true);
                            done.run(userId, null, "CANCELLED");
                        });
                    }
                }

                @Override
                public void onError(@NonNull GetCredentialException err2) {
                    if (cancelled[0]) {
                        return;
                    }
                    if (useOrigin && (err2.getCause() instanceof SecurityException
                            || (err2.getMessage() != null && err2.getMessage().contains("CREDENTIAL_MANAGER_SET_ORIGIN")))) {
                        requestPasskeyLoginCredential(
                            context,
                            currentAccount,
                            clickedButton,
                            credentialManager,
                            requestJson,
                            clientDataHash,
                            clientDataJSON,
                            rpId,
                            false,
                            cancelled,
                            cancel,
                            done
                        );
                        return;
                    }
                    if (err2 instanceof NoCredentialException) {
                        done.run(0L, null, "EMPTY");
                    } else if (err2 instanceof GetCredentialCancellationException) {
                        done.run(0L, null, "CANCELLED");
                    } else if (err2 instanceof GetCredentialInterruptedException) {
                        done.run(0L, null, "CANCELLED");
                    } else if (err2 != null) {
                        done.run(0L, null, err2.getMessage());
                    }
                }
            });
        } catch (SecurityException e) {
            if (useOrigin) {
                requestPasskeyLoginCredential(
                    context,
                    currentAccount,
                    clickedButton,
                    credentialManager,
                    requestJson,
                    clientDataHash,
                    clientDataJSON,
                    rpId,
                    false,
                    cancelled,
                    cancel,
                    done
                );
            } else {
                FileLog.e(e);
                done.run(0L, null, e.getMessage());
            }
        } catch (Exception e) {
            FileLog.e(e);
            done.run(0L, null, e.getMessage());
        }
    }

    public static byte[] computeClientDataHash(String clientDataJSON) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return md.digest(clientDataJSON.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            return null;
        }
    }

    public static String generateClientDataJSONRaw(boolean get, String challenge, String rpId) throws JSONException {
        JSONObject clientData = new JSONObject();
        clientData.put("type", get ? "webauthn.get" : "webauthn.create");
        clientData.put("challenge", challenge);
        clientData.put("origin", rpId);
        return clientData.toString();
    }

    public static void openSettings(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                CredentialManager.create(activity).createSettingsPendingIntent().send();
            }
        } catch (PendingIntent.CanceledException ignored) {
        }
    }

    public static <T> Continuation<T> ktxCallback(Utilities.Callback2<T, Throwable> done) {
        return ktxCallback(EmptyCoroutineContext.INSTANCE, done);
    }

    public static <T> Continuation<T> ktxCallback(CoroutineContext ctx, Utilities.Callback2<T, Throwable> done) {
        return new Continuation<T>() {
            @NonNull
            @Override
            public CoroutineContext getContext() {
                return ctx;
            }

            @Override
            public void resumeWith(@NonNull Object result) {
                if (result instanceof Result.Failure) {
                    done.run(null, ((Result.Failure) result).exception);
                } else {
                    done.run((T) result, null);
                }
            }
        };
    }

    public static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
