package com.ninebot.speedometer;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

/** 原生 17 / ColorOS 风格确认弹窗：深色圆角卡片 + 底部文字按钮 */
public final class UiDialog {

    private UiDialog() {
    }

    public interface OnConfirm {
        void run();
    }

    public static void confirm(Context ctx, String title, String message,
                               String cancelText, String confirmText,
                               final OnConfirm onConfirm) {
        final Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.dialog_confirm);
        d.setCanceledOnTouchOutside(true);

        TextView t = (TextView) d.findViewById(R.id.dialog_title);
        TextView m = (TextView) d.findViewById(R.id.dialog_message);
        TextView cancel = (TextView) d.findViewById(R.id.dialog_cancel);
        TextView ok = (TextView) d.findViewById(R.id.dialog_confirm);
        t.setText(title);
        m.setText(message);
        cancel.setText(cancelText);
        ok.setText(confirmText);

        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                if (onConfirm != null) {
                    onConfirm.run();
                }
            }
        });

        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.55f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (w != null) {
            float dpi = ctx.getResources().getDisplayMetrics().density;
            int max = Math.round(360f * dpi);
            int width = Math.min(ctx.getResources().getDisplayMetrics().widthPixels
                    - Math.round(48 * dpi), max);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
