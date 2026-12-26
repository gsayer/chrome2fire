package local.chrome2fire;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;

final class PairingView extends LinearLayout {
    private static final int LIGHT = 0xfffdf7fa;
    private static final int MUTED = 0xffc6bfcc;
    private static final int PINK = 0xffff91ac;
    private final TextView code;
    private final TextView address;
    private final LinearLayout installer;
    private final TextView url;

    PairingView(Context context) {
        super(context);
        setBackgroundColor(0xff19171c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(56), dp(30), dp(56), dp(58));

        LinearLayout brand = row();
        ImageView icon = new ImageView(context);
        try (java.io.InputStream stream = context.getAssets().open("lips.png")) {
            icon.setImageBitmap(android.graphics.BitmapFactory.decodeStream(stream));
            brand.addView(icon, new LayoutParams(dp(42), dp(42)));
        } catch (IOException ignored) {}
        TextView name = text(brand, "Chrome2Fire", 22, LIGHT, true);
        name.setPadding(dp(12), 0, 0, 0);

        LinearLayout content = row();
        content.setPadding(0, dp(36), 0, dp(26));
        LinearLayout intro = column();
        content.addView(intro, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        text(intro, "Prête à diffuser", 36, LIGHT, true);
        TextView help = text(intro, "Dans Chrome, ouvre l’extension\net choisis « Caster l’onglet ».", 19, MUTED, false);
        help.setPadding(0, dp(10), 0, 0);
        TextView shortcut = text(intro, "Cmd + Maj + Y", 23, PINK, true);
        shortcut.setPadding(0, dp(20), 0, 0);
        text(intro, "Démarrer ou arrêter sur Mac", 16, MUTED, false);
        LinearLayout details = column();
        details.setPadding(dp(30), dp(24), dp(30), dp(24));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xff2c2731);
        background.setCornerRadius(dp(18));
        details.setBackground(background);
        content.addView(details, new LayoutParams(dp(330), LayoutParams.WRAP_CONTENT));
        text(details, "Première connexion", 18, LIGHT, true);
        TextView caption = text(details, "Adresse de la télé", 15, MUTED, false);
        caption.setPadding(0, dp(16), 0, 0);
        address = text(details, "", 23, LIGHT, false);
        TextView label = text(details, "Code de connexion", 15, MUTED, false);
        label.setPadding(0, dp(14), 0, 0);
        code = text(details, "", 36, PINK, true);
        code.setLetterSpacing(0.09f);

        installer = row();
        text(installer, "Installer l’extension sur un autre Mac", 16, MUTED, false);
        url = text(installer, "", 17, PINK, true);
        url.setPadding(dp(16), 0, 0, 0);
    }

    void show(String ip, String pin, boolean available) {
        address.setText(ip);
        code.setText(pin);
        url.setText("http://" + ip + ":8790");
        installer.setVisibility(available ? View.VISIBLE : View.GONE);
        setVisibility(View.VISIBLE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return row;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        return column;
    }

    private TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView text = new TextView(getContext());
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        parent.addView(text);
        return text;
    }
}
