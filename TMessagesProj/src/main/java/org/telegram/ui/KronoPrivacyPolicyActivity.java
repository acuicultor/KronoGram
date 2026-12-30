package org.telegram.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * In-app viewer for KronoGram's bundled bilingual privacy policy HTML,
 * matching the active app language and theme without depending on external hosting,
 * with quick actions to open the web or GitHub version externally.
 */
public class KronoPrivacyPolicyActivity extends BaseFragment {

    private static final int MENU_OPEN_WEB = 1;
    private static final int MENU_OPEN_GITHUB = 2;
    private static final String LOCAL_POLICY_URL = "file:///android_asset/privacy-policy.html";

    private WebView webView;
    private FrameLayout rootLayout;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);

        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(LocaleController.getString(R.string.KronoPrivacyPolicy));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_OPEN_WEB) {
                    if (getParentActivity() != null) {
                        Browser.openUrl(getParentActivity(), KronoConfig.getPrivacyPolicyWebUrl());
                    }
                } else if (id == MENU_OPEN_GITHUB) {
                    if (getParentActivity() != null) {
                        Browser.openUrl(getParentActivity(), KronoConfig.getPrivacyPolicyGitHubUrl());
                    }
                }
            }
        });

        SimpleActionBarMenu menu = simpleActionBar.createMenu();
        ActionBarMenuItem moreItem = menu.addItem(0, R.drawable.ic_ab_other);
        moreItem.addSubItem(MENU_OPEN_WEB, R.drawable.msg_openin, LocaleController.getString(R.string.OpenInExternalApp));
        moreItem.addSubItem(MENU_OPEN_GITHUB, R.drawable.msg_link, LocaleController.getString(R.string.KronoGitHub));

        final boolean darkTheme = Theme.isCurrentThemeDark();
        rootLayout = new FrameLayout(context);
        rootLayout.setBackgroundColor(darkTheme ? 0xff0b1120 : 0xfff8fafc);
        fragmentView = rootLayout;

        try {
            webView = new WebView(context);
            webView.setBackgroundColor(darkTheme ? 0xff0b1120 : 0xfff8fafc);
            webView.setVerticalScrollBarEnabled(true);

            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(false);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
            settings.setSaveFormData(false);
            if (Build.VERSION.SDK_INT >= 19) {
                settings.setLayoutAlgorithm(WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING);
            }

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    if (request == null || request.getUrl() == null) {
                        return true;
                    }
                    return handleNavigation(request.getUrl().toString());
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    return handleNavigation(url);
                }
            });

            FrameLayout.LayoutParams lp = LayoutHelper.createFrame(
                    LayoutHelper.MATCH_PARENT,
                    LayoutHelper.MATCH_PARENT,
                    Gravity.TOP | Gravity.LEFT,
                    0,
                    0,
                    0,
                    0
            );
            lp.topMargin = AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight();
            lp.bottomMargin = AndroidUtilities.navigationBarHeight;
            rootLayout.addView(webView, lp);

            ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                if (webView != null && webView.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) webView.getLayoutParams();
                    int top = Math.max(AndroidUtilities.statusBarHeight, bars.top) + ActionBar.getCurrentActionBarHeight();
                    int bottom = Math.max(AndroidUtilities.navigationBarHeight, bars.bottom);
                    if (params.topMargin != top || params.bottomMargin != bottom) {
                        params.topMargin = top;
                        params.bottomMargin = bottom;
                        webView.setLayoutParams(params);
                    }
                }
                return insets;
            });

            String rawLang = KronoConfig.getPrivacyPolicyLanguageCode();
            String lang = (rawLang != null && rawLang.matches("^[a-zA-Z]{2,8}(-[a-zA-Z0-9]{1,8})?$")) ? rawLang : "en";
            String themeParam = darkTheme ? "dark" : "light";
            webView.loadUrl(LOCAL_POLICY_URL + "?lang=" + lang + "&theme=" + themeParam);
        } catch (Throwable e) {
            FileLog.e(e);
            if (getParentActivity() != null) {
                Browser.openUrl(getParentActivity(), KronoConfig.getPrivacyPolicyGitHubUrl());
            }
            AndroidUtilities.runOnUIThread(this::finishFragment);
        }

        return fragmentView;
    }

    private boolean handleNavigation(String url) {
        if (TextUtils.isEmpty(url)) {
            return true;
        }
        if (url.equals(LOCAL_POLICY_URL)
                || url.startsWith(LOCAL_POLICY_URL + "?")
                || url.startsWith(LOCAL_POLICY_URL + "#")) {
            return false;
        }
        if (getParentActivity() == null) {
            return true;
        }
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            if ("mailto".equalsIgnoreCase(scheme)) {
                Intent intent = new Intent(Intent.ACTION_SENDTO, uri);
                getParentActivity().startActivity(intent);
            } else if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                Browser.openUrl(getParentActivity(), url);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return true;
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (webView != null && webView.canGoBack()) {
            if (invoked) {
                webView.goBack();
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (webView != null) {
            try {
                ViewParent parent = webView.getParent();
                if (parent instanceof ViewGroup) {
                    ((ViewGroup) parent).removeView(webView);
                }
                webView.stopLoading();
                webView.loadUrl("about:blank");
                webView.destroy();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            webView = null;
        }
    }
}
