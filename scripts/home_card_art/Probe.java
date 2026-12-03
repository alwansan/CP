package cpdl.homecardprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

public final class Probe extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> {
            try {
                verifyCard();
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        if (failure.get() != null) {
            result.putString("error", android.util.Log.getStackTraceString(failure.get()));
            finish(Activity.RESULT_CANCELED, result);
            return;
        }
        result.putString("home_card", "CP_HOME_CARD_INFLATE_DRAW_PASS");
        finish(Activity.RESULT_OK, result);
    }

    private void verifyCard() throws Exception {
        Context target = getTargetContext();
        ClassLoader loader = target.getClassLoader();
        int theme = target.getResources().getIdentifier("AppTheme", "style", target.getPackageName());
        if (theme == 0) throw new AssertionError("missing original application theme");
        Context context = new ContextThemeWrapper(target, theme);
        Class<?> type = loader.loadClass("com.shabakaty.cinemana.home.HomePosterAdapter");
        Class<?> listener = loader.loadClass("com.shabakaty.downloader.pk");
        Object adapter = type.getConstructor(java.util.List.class, listener)
            .newInstance(Collections.emptyList(), null);
        FrameLayout parent = new FrameLayout(context);
        Object holder = type.getMethod("onCreateViewHolder", ViewGroup.class, int.class)
            .invoke(adapter, parent, 0);
        Object binding = holder.getClass().getField("a").get(holder);
        if (!binding.getClass().getName().equals("com.shabakaty.downloader.g42")) {
            throw new AssertionError("unexpected poster binding");
        }
        View card = (View) binding.getClass().getMethod("getRoot").invoke(binding);
        int titleId = target.getResources().getIdentifier("video_title", "id", target.getPackageName());
        TextView title = card.findViewById(titleId);
        if (title == null || title.getEllipsize() != android.text.TextUtils.TruncateAt.END) {
            throw new AssertionError("dedicated Home layout was not inflated");
        }
        title.setText("CP Home poster fixture");
        parent.addView(card);
        parent.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY));
        parent.layout(0, 0, 480, 640);
        if (title.getWidth() <= 0 || title.getHeight() <= 0) throw new AssertionError("fixture title not laid out");
        Bitmap bitmap = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888);
        try {
            parent.draw(new Canvas(bitmap));
        } finally {
            bitmap.recycle();
        }
    }
}
