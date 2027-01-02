package org.telegram.ui;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

import java.util.concurrent.Executor;

public final class KronoHiddenLockHelper {

    private KronoHiddenLockHelper() {
    }

    public static boolean canUseBiometrics(Context context) {
        if (context == null) {
            context = ApplicationLoader.applicationContext;
        }
        if (context == null) {
            return false;
        }
        try {
            int result = BiometricManager.from(context).canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.BIOMETRIC_WEAK
            );
            return result == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public static boolean canUseDeviceCredential(Context context) {
        if (context == null) {
            context = ApplicationLoader.applicationContext;
        }
        if (context == null) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                int res = BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                return res == BiometricManager.BIOMETRIC_SUCCESS;
            }
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isDeviceSecure();
        } catch (Throwable t) {
            FileLog.e(t);
            return false;
        }
    }

    public static boolean isProtectionConfigured(Context context) {
        KronoConfig.loadConfig();
        return KronoConfig.hasHiddenPasscode()
                || KronoConfig.isBiometricVaultProtectionActive()
                || (KronoConfig.hiddenUseBiometric && canUseBiometrics(context));
    }

    public static void ensureProtectionConfigured(BaseFragment fragment, Runnable onReady) {
        ensureProtectionConfigured(fragment, onReady, null);
    }

    public static void ensureProtectionConfigured(BaseFragment fragment, Runnable onReady, Runnable onCancel) {
        if (fragment == null || fragment.getParentActivity() == null) {
            if (onCancel != null) {
                onCancel.run();
            }
            return;
        }
        Activity activity = fragment.getParentActivity();
        if (isProtectionConfigured(activity)) {
            if (onReady != null) {
                onReady.run();
            }
            return;
        }
        final boolean[] resolved = new boolean[1];
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoVaultProtectTitle));
        builder.setMessage(LocaleController.getString(R.string.KronoVaultProtectMsg));
        builder.setPositiveButton(LocaleController.getString(R.string.KronoConfigure), (d, w) -> {
            resolved[0] = true;
            showSetupLockDialog(fragment, () -> {
                if (isProtectionConfigured(activity)) {
                    if (onReady != null) {
                        onReady.run();
                    }
                } else if (onCancel != null) {
                    onCancel.run();
                }
            }, onCancel);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog dialog = builder.create();
        DialogInterface.OnDismissListener dismissListener = d -> {
            if (!resolved[0] && onCancel != null) {
                resolved[0] = true;
                onCancel.run();
            }
        };
        if (fragment.showDialog(dialog, true, dismissListener) == null && !resolved[0] && onCancel != null) {
            resolved[0] = true;
            onCancel.run();
        }
    }

    public static void authenticate(BaseFragment fragment, String title, String subtitle, Runnable onSuccess) {
        authenticate(fragment, title, subtitle, onSuccess, null);
    }

    public static void authenticate(BaseFragment fragment, String title, String subtitle, Runnable onSuccess, Runnable onCancel) {
        authenticate(fragment, title, subtitle, false, onSuccess, onCancel);
    }

    public static void authenticate(BaseFragment fragment, String title, String subtitle, boolean forceReauth, Runnable onSuccess, Runnable onCancel) {
        if (fragment == null || fragment.getParentActivity() == null) {
            if (onCancel != null) {
                onCancel.run();
            }
            return;
        }
        Activity activity = fragment.getParentActivity();
        KronoConfig.loadConfig();

        if (!isProtectionConfigured(activity)) {
            ensureProtectionConfigured(fragment, () -> {
                KronoConfig.setHiddenVaultDecoyActive(false);
                KronoConfig.setHiddenVaultUnlocked(true);
                if (onSuccess != null) {
                    onSuccess.run();
                }
            }, onCancel);
            return;
        }

        if (!forceReauth && KronoConfig.isHiddenVaultUnlocked()) {
            if (onSuccess != null) {
                onSuccess.run();
            }
            return;
        }

        boolean hasBio = KronoConfig.hiddenUseBiometric && canUseBiometrics(activity);
        boolean hasPass = KronoConfig.hasHiddenPasscode();

        if (hasBio && activity instanceof FragmentActivity) {
            showBiometricPrompt((FragmentActivity) activity, title, subtitle, hasPass, () -> {
                KronoConfig.markHiddenBiometricConfirmed();
                KronoConfig.resetHiddenVaultFailedAttempts();
                KronoConfig.setHiddenVaultDecoyActive(false);
                KronoConfig.setHiddenVaultUnlocked(true);
                if (onSuccess != null) {
                    onSuccess.run();
                }
            }, () -> {
                if (hasPass) {
                    showVerifyPasscodeDialog(fragment, forceReauth, onSuccess, onCancel);
                } else if (onCancel != null) {
                    onCancel.run();
                }
            }, onCancel);
        } else if (hasPass) {
            showVerifyPasscodeDialog(fragment, forceReauth, onSuccess, onCancel);
        } else if (KronoConfig.isBiometricVaultProtectionActive()) {
            // Fail-closed: vault was protected with biometrics-only, and biometrics is currently unavailable.
            // Try OS device credential (screen lock PIN/pattern/password) if configured; never reset lock without auth.
            if (activity instanceof FragmentActivity && canUseDeviceCredential(activity)) {
                showDeviceCredentialPrompt((FragmentActivity) activity, title, subtitle, () -> {
                    KronoConfig.resetHiddenVaultFailedAttempts();
                    KronoConfig.setHiddenVaultDecoyActive(false);
                    KronoConfig.setHiddenVaultUnlocked(true);
                    if (onSuccess != null) {
                        onSuccess.run();
                    }
                }, onCancel);
            } else {
                Toast.makeText(activity, LocaleController.getString(R.string.KronoVaultBioUnavailableFailClosed), Toast.LENGTH_LONG).show();
                if (onCancel != null) {
                    onCancel.run();
                }
            }
        } else if (onCancel != null) {
            onCancel.run();
        }
    }

    @SuppressWarnings("deprecation")
    private static void showDeviceCredentialPrompt(FragmentActivity activity, String title, String subtitle, Runnable onSuccess, Runnable onCancel) {
        try {
            Executor executor = ContextCompat.getMainExecutor(activity);
            BiometricPrompt prompt = new BiometricPrompt(activity, executor, new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_CANCELED) {
                        String msg = !TextUtils.isEmpty(errString) ? errString.toString() : LocaleController.getString(R.string.KronoVaultBioUnavailableFailClosed);
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                    }
                    if (onCancel != null) {
                        onCancel.run();
                    }
                }

                @Override
                public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                    if (onSuccess != null) {
                        onSuccess.run();
                    }
                }

                @Override
                public void onAuthenticationFailed() {
                    // System screen lock handles retries.
                }
            });
            BiometricPrompt.PromptInfo.Builder infoBuilder = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(TextUtils.isEmpty(title) ? LocaleController.getString(R.string.KronoVaultTitle) : title)
                    .setSubtitle(TextUtils.isEmpty(subtitle) ? LocaleController.getString(R.string.KronoVaultVerifySubtitle) : subtitle);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                infoBuilder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL
                );
            } else {
                infoBuilder.setDeviceCredentialAllowed(true);
            }
            prompt.authenticate(infoBuilder.build());
        } catch (Throwable t) {
            FileLog.e(t);
            Toast.makeText(activity, LocaleController.getString(R.string.KronoVaultBioUnavailableFailClosed), Toast.LENGTH_LONG).show();
            if (onCancel != null) {
                onCancel.run();
            }
        }
    }

    private static void showBiometricPrompt(FragmentActivity activity, String title, String subtitle, boolean hasFallbackPasscode, Runnable onSuccess, Runnable onFallback, Runnable onCancel) {
        try {
            Executor executor = ContextCompat.getMainExecutor(activity);
            BiometricPrompt prompt = new BiometricPrompt(activity, executor, new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        if (hasFallbackPasscode && onFallback != null) {
                            onFallback.run();
                        } else if (onCancel != null) {
                            onCancel.run();
                        }
                        return;
                    }
                    if (errorCode == BiometricPrompt.ERROR_USER_CANCELED || errorCode == BiometricPrompt.ERROR_CANCELED) {
                        if (onCancel != null) {
                            onCancel.run();
                        }
                        return;
                    }
                    if (hasFallbackPasscode && onFallback != null) {
                        onFallback.run();
                    } else {
                        String msg = !TextUtils.isEmpty(errString) ? errString.toString() : LocaleController.getString(R.string.KronoBioAuthError);
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                        if (onCancel != null) {
                            onCancel.run();
                        }
                    }
                }

                @Override
                public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                    if (onSuccess != null) {
                        onSuccess.run();
                    }
                }

                @Override
                public void onAuthenticationFailed() {
                    // System prompt handles retries; user can also switch to PIN/password via negative button.
                }
            });
            String negText;
            if (hasFallbackPasscode) {
                negText = LocaleController.getString(KronoConfig.hiddenLockType == KronoConfig.HIDDEN_LOCK_PIN ? R.string.KronoUsePin : R.string.KronoUsePass);
            } else {
                negText = LocaleController.getString(R.string.Cancel);
            }
            BiometricPrompt.PromptInfo promptInfo = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(TextUtils.isEmpty(title) ? LocaleController.getString(R.string.KronoVaultTitle) : title)
                    .setSubtitle(TextUtils.isEmpty(subtitle) ? LocaleController.getString(R.string.KronoVaultVerifySubtitle) : subtitle)
                    .setNegativeButtonText(negText)
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .build();
            prompt.authenticate(promptInfo);
        } catch (Throwable t) {
            FileLog.e(t);
            if (hasFallbackPasscode && onFallback != null) {
                onFallback.run();
            } else {
                Toast.makeText(activity, LocaleController.getString(R.string.KronoBioUnavailable), Toast.LENGTH_SHORT).show();
                if (onCancel != null) {
                    onCancel.run();
                }
            }
        }
    }

    public static void showVerifyPasscodeDialog(BaseFragment fragment, Runnable onSuccess) {
        showVerifyPasscodeDialog(fragment, false, onSuccess, null);
    }

    public static void showVerifyPasscodeDialog(BaseFragment fragment, Runnable onSuccess, Runnable onCancel) {
        showVerifyPasscodeDialog(fragment, false, onSuccess, onCancel);
    }

    private static void showVerifyPasscodeDialog(BaseFragment fragment, boolean forceReauth, Runnable onSuccess, Runnable onCancel) {
        if (fragment == null || fragment.getParentActivity() == null) {
            if (onCancel != null) {
                onCancel.run();
            }
            return;
        }
        Activity activity = fragment.getParentActivity();
        boolean isPin = KronoConfig.hiddenLockType == KronoConfig.HIDDEN_LOCK_PIN;

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), AndroidUtilities.dp(4));

        EditTextBoldCursor editText = new EditTextBoldCursor(activity);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, fragment.getResourceProvider()));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, fragment.getResourceProvider()));
        editText.setHeaderHintColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader, fragment.getResourceProvider()));
        editText.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()));
        editText.setCursorSize(AndroidUtilities.dp(20));
        editText.setCursorWidth(1.5f);
        editText.setSingleLine(true);
        editText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        editText.setHint(LocaleController.getString(isPin ? R.string.KronoEnterPin : R.string.KronoEnterPass));
        editText.setInputType(isPin
                ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD)
                : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
        if (isPin) {
            editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        }
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42));

        TextView errorView = new TextView(activity);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        errorView.setTextColor(Theme.getColor(Theme.key_text_RedRegular, fragment.getResourceProvider()));
        errorView.setVisibility(View.GONE);
        errorView.setPadding(0, AndroidUtilities.dp(6), 0, 0);
        container.addView(errorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(isPin ? R.string.KronoVaultPinTitle : R.string.KronoVaultPassTitle));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.KronoUnlock), null);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        if (KronoConfig.hiddenUseBiometric && canUseBiometrics(activity) && activity instanceof FragmentActivity) {
            builder.setNeutralButton(LocaleController.getString(R.string.KronoBiometrics), null);
        }

        final boolean[] resolved = new boolean[1];
        AlertDialog dialog = builder.create();
        DialogInterface.OnDismissListener dismissListener = d -> {
            if (!resolved[0] && onCancel != null) {
                resolved[0] = true;
                onCancel.run();
            }
        };
        if (fragment.showDialog(dialog, true, dismissListener) == null) {
            if (!resolved[0] && onCancel != null) {
                resolved[0] = true;
                onCancel.run();
            }
            return;
        }

        final View posBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        final boolean[] verifying = new boolean[1];

        long initialRemainingMs = KronoConfig.getHiddenVaultLockoutRemainingMs();
        if (initialRemainingMs > 0L) {
            int sec = Math.max(1, (int) Math.ceil(initialRemainingMs / 1000.0));
            errorView.setText(LocaleController.formatString(R.string.KronoVaultLockedCooldown, sec));
            errorView.setVisibility(View.VISIBLE);
        }

        Runnable submitAction = () -> {
            if (verifying[0] || resolved[0]) {
                return;
            }
            long remainingMs = KronoConfig.getHiddenVaultLockoutRemainingMs();
            if (remainingMs > 0L) {
                int sec = Math.max(1, (int) Math.ceil(remainingMs / 1000.0));
                errorView.setText(LocaleController.formatString(R.string.KronoVaultLockedCooldown, sec));
                errorView.setVisibility(View.VISIBLE);
                AndroidUtilities.shakeView(editText);
                return;
            }
            final String value = editText.getText() != null ? editText.getText().toString() : "";
            verifying[0] = true;
            if (posBtn != null) {
                posBtn.setEnabled(false);
            }
            Utilities.globalQueue.postRunnable(() -> {
                final boolean matchedPanic = !forceReauth && KronoConfig.verifyHiddenPanicPasscode(value);
                final boolean matchedDecoy = !forceReauth && !matchedPanic && KronoConfig.verifyHiddenDecoyPasscode(value);
                final boolean matchedReal = !matchedPanic && !matchedDecoy && KronoConfig.verifyHiddenPasscode(value);
                final boolean matchedAny = matchedPanic || matchedDecoy || matchedReal;
                final long cooldownMs = matchedAny ? 0L : KronoConfig.recordHiddenVaultFailedAttempt();
                if (matchedAny) {
                    KronoConfig.resetHiddenVaultFailedAttempts();
                }
                AndroidUtilities.runOnUIThread(() -> {
                    verifying[0] = false;
                    if (posBtn != null) {
                        posBtn.setEnabled(true);
                    }
                    if (resolved[0] || fragment.getParentActivity() == null || !dialog.isShowing()) {
                        return;
                    }
                    if (matchedPanic) {
                        resolved[0] = true;
                        AndroidUtilities.hideKeyboard(editText);
                        dialog.dismiss();
                        executeHiddenPanicAction(fragment);
                        if (onCancel != null) {
                            onCancel.run();
                        }
                    } else if (matchedDecoy) {
                        resolved[0] = true;
                        AndroidUtilities.hideKeyboard(editText);
                        dialog.dismiss();
                        KronoConfig.setHiddenVaultDecoyActive(true);
                        KronoConfig.setHiddenVaultUnlocked(true);
                        if (onSuccess != null) {
                            onSuccess.run();
                        }
                    } else if (matchedReal) {
                        resolved[0] = true;
                        AndroidUtilities.hideKeyboard(editText);
                        dialog.dismiss();
                        KronoConfig.setHiddenVaultDecoyActive(false);
                        KronoConfig.setHiddenVaultUnlocked(true);
                        if (onSuccess != null) {
                            onSuccess.run();
                        }
                    } else {
                        if (cooldownMs > 0L) {
                            int sec = Math.max(1, (int) Math.ceil(cooldownMs / 1000.0));
                            errorView.setText(LocaleController.formatString(R.string.KronoVaultLockedCooldown, sec));
                        } else {
                            errorView.setText(LocaleController.getString(isPin ? R.string.KronoWrongPin : R.string.KronoWrongPass));
                        }
                        errorView.setVisibility(View.VISIBLE);
                        editText.setText("");
                        AndroidUtilities.shakeView(editText);
                    }
                });
            });
        };

        editText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitAction.run();
                return true;
            }
            return false;
        });

        if (posBtn != null) {
            posBtn.setOnClickListener(v -> submitAction.run());
        }
        View neuBtn = dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
        if (neuBtn != null && activity instanceof FragmentActivity) {
            neuBtn.setOnClickListener(v -> {
                resolved[0] = true;
                AndroidUtilities.hideKeyboard(editText);
                dialog.dismiss();
                authenticate(fragment, LocaleController.getString(R.string.KronoVaultTitle), LocaleController.getString(R.string.KronoVaultVerifySubtitle), forceReauth, onSuccess, onCancel);
            });
        }
        editText.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(editText), 120);
    }

    public static void showSetupLockDialog(BaseFragment fragment, Runnable onUpdated) {
        showSetupLockDialog(fragment, onUpdated, null);
    }

    public static void showSetupLockDialog(BaseFragment fragment, Runnable onUpdated, Runnable onCancel) {
        if (fragment == null || fragment.getParentActivity() == null) {
            if (onCancel != null) {
                onCancel.run();
            }
            return;
        }
        Activity activity = fragment.getParentActivity();
        if (isProtectionConfigured(activity)) {
            authenticate(fragment, LocaleController.getString(R.string.KronoVaultSecurity), LocaleController.getString(R.string.KronoVaultConfirmChange), true, () -> showSetupOptionsInternal(fragment, onUpdated, onCancel), onCancel);
        } else {
            showSetupOptionsInternal(fragment, onUpdated, onCancel);
        }
    }

    private static void showSetupOptionsInternal(BaseFragment fragment, Runnable onUpdated, Runnable onCancel) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            if (onCancel != null) {
                onCancel.run();
            }
            return;
        }
        boolean bioAvailable = canUseBiometrics(activity);
        boolean hasPass = KronoConfig.hasHiddenPasscode();

        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> actions = new java.util.ArrayList<>();

        labels.add(LocaleController.getString(R.string.KronoLockOptPin));
        actions.add(() -> showSetSecretDialog(fragment, KronoConfig.HIDDEN_LOCK_PIN, onUpdated, onCancel));

        labels.add(LocaleController.getString(R.string.KronoLockOptPass));
        actions.add(() -> showSetSecretDialog(fragment, KronoConfig.HIDDEN_LOCK_PASSWORD, onUpdated, onCancel));

        if (bioAvailable) {
            labels.add(LocaleController.getString(hasPass ? R.string.KronoLockOptBioOnlyRemove : R.string.KronoLockOptBioDevice));
            actions.add(() -> {
                KronoConfig.clearHiddenPasscode();
                KronoConfig.setHiddenUseBiometric(true);
                KronoConfig.markHiddenBiometricConfirmed();
                if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.KronoBioEnabled)).show();
                }
                if (onUpdated != null) {
                    onUpdated.run();
                }
            });
        }

        if (hasPass || KronoConfig.hiddenUseBiometric) {
            labels.add(LocaleController.getString(R.string.KronoDisableLock));
            actions.add(() -> {
                KronoConfig.clearHiddenPasscode();
                KronoConfig.setHiddenUseBiometric(false);
                if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.KronoLockDisabled)).show();
                }
                if (onUpdated != null) {
                    onUpdated.run();
                }
            });
        }

        final boolean[] optionSelected = new boolean[1];
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoVaultLockTitle));
        builder.setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
            if (which >= 0 && which < actions.size()) {
                optionSelected[0] = true;
                actions.get(which).run();
            }
        });
        AlertDialog dialog = builder.create();
        DialogInterface.OnDismissListener dismissListener = d -> {
            if (!optionSelected[0] && onCancel != null) {
                optionSelected[0] = true;
                onCancel.run();
            }
        };
        if (fragment.showDialog(dialog, true, dismissListener) == null && !optionSelected[0] && onCancel != null) {
            optionSelected[0] = true;
            onCancel.run();
        }
    }

    private static void showSetSecretDialog(BaseFragment fragment, int lockType, Runnable onUpdated, Runnable onCancel) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            if (onCancel != null) {
                onCancel.run();
            }
            return;
        }
        boolean isPin = lockType == KronoConfig.HIDDEN_LOCK_PIN;

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), AndroidUtilities.dp(4));

        EditTextBoldCursor firstInput = new EditTextBoldCursor(activity);
        firstInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        firstInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, fragment.getResourceProvider()));
        firstInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, fragment.getResourceProvider()));
        firstInput.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()));
        firstInput.setSingleLine(true);
        firstInput.setHint(LocaleController.getString(isPin ? R.string.KronoNewPinHint : R.string.KronoNewPassHint));
        firstInput.setInputType(isPin
                ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD)
                : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        firstInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        if (isPin) {
            firstInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        }
        container.addView(firstInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42));

        EditTextBoldCursor confirmInput = new EditTextBoldCursor(activity);
        confirmInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        confirmInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, fragment.getResourceProvider()));
        confirmInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, fragment.getResourceProvider()));
        confirmInput.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()));
        confirmInput.setSingleLine(true);
        confirmInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        confirmInput.setHint(LocaleController.getString(isPin ? R.string.KronoRepeatPin : R.string.KronoRepeatPass));
        confirmInput.setInputType(firstInput.getInputType());
        confirmInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        if (isPin) {
            confirmInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        }
        container.addView(confirmInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 10, 0, 0));

        TextView errorView = new TextView(activity);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        errorView.setGravity(Gravity.START);
        errorView.setTextColor(Theme.getColor(Theme.key_text_RedRegular, fragment.getResourceProvider()));
        errorView.setVisibility(View.GONE);
        errorView.setPadding(0, AndroidUtilities.dp(6), 0, 0);
        container.addView(errorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(isPin ? R.string.KronoSetupPin : R.string.KronoSetupPass));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), null);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);

        final boolean[] saved = new boolean[1];
        AlertDialog dialog = builder.create();
        DialogInterface.OnDismissListener dismissListener = d -> {
            if (!saved[0] && onCancel != null) {
                saved[0] = true;
                onCancel.run();
            }
        };
        if (fragment.showDialog(dialog, true, dismissListener) == null) {
            if (!saved[0] && onCancel != null) {
                saved[0] = true;
                onCancel.run();
            }
            return;
        }

        final View posBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        final boolean[] saving = new boolean[1];

        Runnable saveAction = () -> {
            if (saving[0] || saved[0]) {
                return;
            }
            final String v1 = firstInput.getText() != null ? firstInput.getText().toString() : "";
            String v2 = confirmInput.getText() != null ? confirmInput.getText().toString() : "";
            if (v1.length() < 4) {
                errorView.setText(LocaleController.getString(isPin ? R.string.KronoPinMinErr : R.string.KronoPassMinErr));
                errorView.setVisibility(View.VISIBLE);
                AndroidUtilities.shakeView(firstInput);
                return;
            }
            if (!v1.equals(v2)) {
                errorView.setText(LocaleController.getString(R.string.KronoMismatchRetry));
                errorView.setVisibility(View.VISIBLE);
                confirmInput.setText("");
                AndroidUtilities.shakeView(confirmInput);
                return;
            }
            saving[0] = true;
            if (posBtn != null) {
                posBtn.setEnabled(false);
            }
            Utilities.globalQueue.postRunnable(() -> {
                KronoConfig.setHiddenPasscode(lockType, v1);
                AndroidUtilities.runOnUIThread(() -> {
                    saving[0] = false;
                    saved[0] = true;
                    AndroidUtilities.hideKeyboard(confirmInput);
                    try {
                        if (dialog.isShowing()) {
                            dialog.dismiss();
                        }
                    } catch (Exception ignore) {
                    }
                    if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, LocaleController.getString(isPin ? R.string.KronoPinSaved : R.string.KronoPassSaved)).show();
                    }
                    if (onUpdated != null) {
                        onUpdated.run();
                    }
                });
            });
        };

        confirmInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveAction.run();
                return true;
            }
            return false;
        });

        if (posBtn != null) {
            posBtn.setOnClickListener(v -> saveAction.run());
        }
        firstInput.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(firstInput), 120);
    }

    public static void authenticateForDialog(BaseFragment fragment, int account, long dialogId, Runnable onSuccess, Runnable onCancel) {
        if (fragment == null || fragment.getParentActivity() == null) {
            if (onCancel != null) {
                onCancel.run();
            }
            return;
        }
        if (KronoConfig.isDialogSessionUnlocked(account, dialogId)) {
            if (onSuccess != null) {
                onSuccess.run();
            }
            return;
        }
        Activity activity = fragment.getParentActivity();
        KronoConfig.loadConfig();
        if (!isProtectionConfigured(activity)) {
            KronoConfig.setDialogSessionUnlocked(account, dialogId, true);
            if (onSuccess != null) {
                onSuccess.run();
            }
            return;
        }
        boolean wasVaultUnlocked = KronoConfig.isHiddenVaultUnlocked();
        authenticate(
                fragment,
                LocaleController.getString(R.string.KronoChatLockAuthTitle),
                LocaleController.getString(R.string.KronoChatLockAuthSubtitle),
                true,
                () -> {
                    if (!wasVaultUnlocked) {
                        KronoConfig.setHiddenVaultUnlocked(false);
                    }
                    KronoConfig.setDialogSessionUnlocked(account, dialogId, true);
                    if (onSuccess != null) {
                        onSuccess.run();
                    }
                },
                onCancel
        );
    }

    public static void executeHiddenPanicAction(BaseFragment fragment) {
        KronoConfig.loadConfig();
        final int action = KronoConfig.hiddenPanicAction;
        final int currentAcc = org.telegram.messenger.UserConfig.selectedAccount;
        KronoConfig.clearAllHiddenVaultItems();
        org.telegram.messenger.KronoTranslateManager.clearCache();

        Runnable finishUi = () -> AndroidUtilities.runOnUIThread(() -> {
            if (action == KronoConfig.PANIC_ACTION_LOGOUT) {
                for (int acc = 0; acc < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; acc++) {
                    try {
                        if (org.telegram.messenger.UserConfig.getInstance(acc).isClientActivated()) {
                            org.telegram.messenger.MessagesController.getInstance(acc).performLogout(1);
                        }
                    } catch (Throwable t) {
                        FileLog.e(t);
                    }
                }
                return;
            }
            for (int acc = 0; acc < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; acc++) {
                try {
                    if (org.telegram.messenger.UserConfig.getInstance(acc).isClientActivated()) {
                        org.telegram.messenger.NotificationCenter.getInstance(acc).postNotificationName(org.telegram.messenger.NotificationCenter.dialogFiltersUpdated);
                        org.telegram.messenger.NotificationCenter.getInstance(acc).postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload, true);
                    }
                } catch (Throwable ignore) {
                }
            }
        });

        if (action == KronoConfig.PANIC_ACTION_WIPE_LOCAL || action == KronoConfig.PANIC_ACTION_LOGOUT) {
            KronoConfig.setPublicPrivacyMode(true);
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    org.telegram.messenger.KronoEditHistoryStore.clearAllHistorySync();
                } catch (Throwable ignore) {
                }
                try {
                    org.telegram.messenger.KronoAntiDeleteStore.clearAllEntriesSync();
                } catch (Throwable ignore) {
                }
                try {
                    org.telegram.messenger.KronoPrivacyShieldStats.resetAll();
                } catch (Throwable ignore) {
                }
                try {
                    org.telegram.messenger.KronoRulesManager.clearMatchLog();
                } catch (Throwable ignore) {
                }
                try {
                    org.telegram.messenger.KronoVoiceTranscriber.clearTranscriptCacheSync();
                } catch (Throwable ignore) {
                }
                try {
                    org.telegram.messenger.KronoChatExporter.clearAllExports();
                } catch (Throwable ignore) {
                }
                try {
                    KronoMessageDetailsHelper.clearClipboardCache();
                } catch (Throwable ignore) {
                }
                try {
                    org.telegram.messenger.KronoTranslateManager.clearCache();
                } catch (Throwable ignore) {
                }
                // Wait for wipe completion before triggering logout so data isn't left on disk
                finishUi.run();
            });
            return;
        }
        finishUi.run();
    }

    public static void showSetSecondaryPasscodeDialog(BaseFragment fragment, boolean isPanic, Runnable onUpdated) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Activity activity = fragment.getParentActivity();
        KronoConfig.loadConfig();
        if (!KronoConfig.hasHiddenPasscode()) {
            Toast.makeText(activity, LocaleController.getString(R.string.KronoVaultSecondaryNeedsPrimary), Toast.LENGTH_LONG).show();
            return;
        }
        authenticate(
                fragment,
                LocaleController.getString(isPanic ? R.string.KronoVaultPanicTitle : R.string.KronoVaultDecoyTitle),
                LocaleController.getString(R.string.KronoVaultConfirmChange),
                true,
                () -> showSecondaryInputDialogInternal(fragment, isPanic, onUpdated),
                null
        );
    }

    private static void showSecondaryInputDialogInternal(BaseFragment fragment, boolean isPanic, Runnable onUpdated) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        boolean isPin = KronoConfig.hiddenLockType == KronoConfig.HIDDEN_LOCK_PIN;
        boolean alreadySet = isPanic ? KronoConfig.hasHiddenPanicPasscode() : KronoConfig.hasHiddenDecoyPasscode();

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), AndroidUtilities.dp(4));

        TextView desc = new TextView(activity);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        desc.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, fragment.getResourceProvider()));
        desc.setText(LocaleController.getString(isPanic ? R.string.KronoVaultPanicDesc : R.string.KronoVaultDecoyDesc));
        container.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        EditTextBoldCursor firstInput = new EditTextBoldCursor(activity);
        firstInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        firstInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, fragment.getResourceProvider()));
        firstInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, fragment.getResourceProvider()));
        firstInput.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()));
        firstInput.setSingleLine(true);
        firstInput.setHint(LocaleController.getString(isPin ? R.string.KronoNewPinHint : R.string.KronoNewPassHint));
        firstInput.setInputType(isPin
                ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD)
                : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        firstInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        if (isPin) {
            firstInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        }
        container.addView(firstInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42));

        EditTextBoldCursor confirmInput = new EditTextBoldCursor(activity);
        confirmInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        confirmInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, fragment.getResourceProvider()));
        confirmInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, fragment.getResourceProvider()));
        confirmInput.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()));
        confirmInput.setSingleLine(true);
        confirmInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        confirmInput.setHint(LocaleController.getString(isPin ? R.string.KronoRepeatPin : R.string.KronoRepeatPass));
        confirmInput.setInputType(firstInput.getInputType());
        confirmInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        if (isPin) {
            confirmInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        }
        container.addView(confirmInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 10, 0, 0));

        TextView errorView = new TextView(activity);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        errorView.setTextColor(Theme.getColor(Theme.key_text_RedRegular, fragment.getResourceProvider()));
        errorView.setVisibility(View.GONE);
        errorView.setPadding(0, AndroidUtilities.dp(6), 0, 0);
        container.addView(errorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(isPanic ? R.string.KronoVaultPanicTitle : R.string.KronoVaultDecoyTitle));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), null);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        if (alreadySet) {
            builder.setNeutralButton(LocaleController.getString(R.string.KronoDisableLock), (d, w) -> {
                if (isPanic) {
                    KronoConfig.setHiddenPanicPasscode("");
                } else {
                    KronoConfig.setHiddenDecoyPasscode("");
                }
                if (onUpdated != null) {
                    onUpdated.run();
                }
            });
        }

        AlertDialog dialog = builder.create();
        fragment.showDialog(dialog);

        View posBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        final boolean[] saving = new boolean[1];
        Runnable saveAction = () -> {
            if (saving[0]) {
                return;
            }
            String v1 = firstInput.getText() != null ? firstInput.getText().toString() : "";
            String v2 = confirmInput.getText() != null ? confirmInput.getText().toString() : "";
            if (v1.length() < 4) {
                errorView.setText(LocaleController.getString(isPin ? R.string.KronoPinMinErr : R.string.KronoPassMinErr));
                errorView.setVisibility(View.VISIBLE);
                AndroidUtilities.shakeView(firstInput);
                return;
            }
            if (!v1.equals(v2)) {
                errorView.setText(LocaleController.getString(R.string.KronoMismatchRetry));
                errorView.setVisibility(View.VISIBLE);
                confirmInput.setText("");
                AndroidUtilities.shakeView(confirmInput);
                return;
            }
            saving[0] = true;
            if (posBtn != null) {
                posBtn.setEnabled(false);
            }
            Utilities.globalQueue.postRunnable(() -> {
                boolean collides = KronoConfig.verifyHiddenPasscode(v1)
                        || (isPanic ? KronoConfig.verifyHiddenDecoyPasscode(v1) : KronoConfig.verifyHiddenPanicPasscode(v1));
                if (!collides) {
                    if (isPanic) {
                        KronoConfig.setHiddenPanicPasscode(v1);
                    } else {
                        KronoConfig.setHiddenDecoyPasscode(v1);
                    }
                }
                AndroidUtilities.runOnUIThread(() -> {
                    saving[0] = false;
                    if (posBtn != null) {
                        posBtn.setEnabled(true);
                    }
                    if (fragment.getParentActivity() == null || !dialog.isShowing()) {
                        return;
                    }
                    if (collides) {
                        errorView.setText(LocaleController.getString(R.string.KronoVaultSecondaryCollision));
                        errorView.setVisibility(View.VISIBLE);
                        AndroidUtilities.shakeView(firstInput);
                        return;
                    }
                    AndroidUtilities.hideKeyboard(confirmInput);
                    try {
                        dialog.dismiss();
                    } catch (Exception ignore) {
                    }
                    if (fragment.getParentActivity() != null && fragment.getFragmentView() != null && BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, LocaleController.getString(R.string.KronoVaultSecondarySaved)).show();
                    }
                    if (onUpdated != null) {
                        onUpdated.run();
                    }
                });
            });
        };
        if (posBtn != null) {
            posBtn.setOnClickListener(v -> saveAction.run());
        }
        confirmInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveAction.run();
                return true;
            }
            return false;
        });
        firstInput.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(firstInput), 120);
    }
}
