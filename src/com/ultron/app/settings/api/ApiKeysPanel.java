package com.ultron.app;

import android.app.Activity;
import android.app.Dialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * API & Connection: one tab per provider. Each provider keeps any number of saved API configurations that can
 * be added (+), tested, selected, edited and deleted. Adding never overwrites an existing key.
 */

final class ApiKeysPanel extends ApiKeysPanelP2 {
    // ------------------------------------------------------------------ add / edit form

    void openForm(final Providers.Entry editing) {
        formProv = tab;
        LinearLayout c = Sheet.container(a);
        c.addView(Ui.title(a, editing == null ? "Add API configuration" : "Edit configuration", 20, Theme.TEXT));

        c.addView(Ui.label(a, "Provider"), Ui.lp(-2, -2, 0, dp(16), 0, dp(6)));
        dropdown = Ui.text(a, "", 15, Theme.TEXT);
        dropdown.setGravity(Gravity.CENTER_VERTICAL);
        dropdown.setBackgroundResource(R.drawable.field_box);
        dropdown.setPadding(dp(16), 0, dp(16), 0);
        c.addView(dropdown, Ui.lp(-1, dp(50)));

        optionsBox = new LinearLayout(a);
        optionsBox.setOrientation(LinearLayout.VERTICAL);
        optionsBox.setVisibility(View.GONE);
        for (final Providers.Preset p : Providers.ALL) {
            TextView o = Ui.text(a, p.label, 14, Theme.TEXT2);
            o.setPadding(dp(16), dp(11), dp(16), dp(11));
            o.setBackground(Theme.rect(a, Theme.SURFACE2, 12, Theme.BORDER_SOFT, 1f));
            o.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    formProv = p.id;
                    optionsBox.setVisibility(View.GONE);
                    buildFields(null);
                }
            });
            optionsBox.addView(o, Ui.lp(-1, -2, 0, dp(6), 0, 0));
        }
        c.addView(optionsBox, Ui.lp(-1, -2));

        fieldsBox = new LinearLayout(a);
        fieldsBox.setOrientation(LinearLayout.VERTICAL);
        c.addView(fieldsBox, Ui.lp(-1, -2));

        formErr = Ui.text(a, "", 12.5f, Theme.RED);
        formErr.setVisibility(View.GONE);
        c.addView(formErr, Ui.lp(-1, -2, 0, dp(12), 0, 0));

        LinearLayout btns = new LinearLayout(a);
        Button cancel = Ui.button(a, "Cancel", Ui.GHOST, 15);
        Button save = Ui.button(a, "Save", Ui.PRIMARY, 15);
        btns.addView(cancel, Ui.lpw(dp(50), 0));
        btns.addView(save, Ui.lpw(dp(50), dp(10)));
        c.addView(btns, Ui.lp(-1, -2, 0, dp(18), 0, 0));

        if (editing == null) {
            dropdown.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    optionsBox.setVisibility(optionsBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                }
            });
        }
        buildFields(editing);

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(c);
        final Dialog d = Sheet.show(a, sv);
        Window w = d.getWindow();
        if (w != null) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (saveForm(editing)) d.dismiss();
            }
        });
    }

    void buildFields(Providers.Entry editing) {
        fieldsBox.removeAllViews();
        formErr.setVisibility(View.GONE);
        Providers.Preset p = Providers.preset(formProv);
        dropdown.setText(p.label + "     \u25BE");

        fieldsBox.addView(Ui.label(a, "Name (optional)"), Ui.lp(-2, -2, 0, dp(14), 0, dp(6)));
        nameIn = Ui.field(a, p.label + " key", false);
        nameIn.setSingleLine(true);
        if (editing != null) nameIn.setText(editing.name);
        fieldsBox.addView(nameIn, Ui.lp(-1, dp(50)));

        urlIn = null;
        if (p.editableUrl) {
            fieldsBox.addView(Ui.label(a, "Server address"), Ui.lp(-2, -2, 0, dp(14), 0, dp(6)));
            urlIn = Ui.field(a, "https://host/v1", false);
            urlIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            urlIn.setSingleLine(true);
            urlIn.setText(editing != null && !editing.url.trim().isEmpty() ? editing.url : p.baseUrl);
            fieldsBox.addView(urlIn, Ui.lp(-1, dp(50)));
        }

        fieldsBox.addView(Ui.label(a, p.needsKey ? "API key" : "API key (optional)"),
            Ui.lp(-2, -2, 0, dp(14), 0, dp(6)));
        LinearLayout keyRow = new LinearLayout(a);
        keyRow.setGravity(Gravity.CENTER_VERTICAL);
        keyIn = Ui.field(a, p.needsKey ? "Paste key" : "Leave empty if not needed", true);
        if (editing != null) keyIn.setText(editing.key);
        final IconView eye = new IconView(a);
        eye.setType(IconView.EYE);
        eye.setColor(Theme.MUTED);
        eye.setBackgroundResource(R.drawable.icon_btn);
        eye.setPadding(dp(11), dp(11), dp(11), dp(11));
        keyRow.addView(keyIn, new LinearLayout.LayoutParams(0, dp(50), 1f));
        keyRow.addView(eye, Ui.lp(dp(44), dp(44), dp(6), 0, 0, 0));
        fieldsBox.addView(keyRow, Ui.lp(-1, -2));
        show = false;
        eye.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                show = !show;
                keyIn.setInputType(InputType.TYPE_CLASS_TEXT | (show
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                keyIn.setSelection(keyIn.getText().length());
                eye.setType(show ? IconView.EYE_OFF : IconView.EYE);
            }
        });
    }

    void formError(String msg) {
        formErr.setText(msg);
        formErr.setVisibility(View.VISIBLE);
    }

    /** Validates and stores the form. Returns true when saved. */
    boolean saveForm(Providers.Entry editing) {
        Providers.Preset p = Providers.preset(formProv);
        String name = nameIn.getText().toString().trim();
        String key = keyIn.getText().toString().trim();
        String url = urlIn == null ? "" : urlIn.getText().toString().trim();
        if (p.needsKey && key.isEmpty()) {
            formError("Paste an API key first.");
            return false;
        }
        if (urlIn != null && !url.startsWith("http://") && !url.startsWith("https://")) {
            formError("The server address must start with http:// or https://");
            return false;
        }
        if (!key.isEmpty()) {
            for (Providers.Entry other : Providers.entries(a, formProv)) {
                if (other.key.equals(key) && (editing == null || !other.id.equals(editing.id))) {
                    formError("This key is already saved as \u201C" + other.name + "\u201D.");
                    return false;
                }
            }
        }
        if (editing == null) Providers.addEntry(a, formProv, name, key, url);
        else Providers.updateEntry(a, formProv, editing.id, name, key, url);
        tab = formProv;
        lastText = null;
        Ui.toast(a, "Saved");
        refresh();
        onChange.run();
        return true;
    }

    ApiKeysPanel(Activity act, LinearLayout parent, Runnable change) {
        a = act;
        onChange = change;
        tab = Providers.activeId(a);
        parent.addView(Ui.label(a, "Providers"), Ui.lp(-2, -2, dp(4), dp(6), 0, dp(8)));
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabs = new LinearLayout(a);
        hs.addView(tabs);
        parent.addView(hs, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
        body = Ui.card(a);
        parent.addView(body, Ui.lp(-1, -2));
        refresh();
    }
}
