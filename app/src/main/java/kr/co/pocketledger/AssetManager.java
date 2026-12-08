package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.database.SQLException;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.DragEvent;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import kr.co.pocketledger.AssetManager;

/* loaded from: classes.dex */
final class AssetManager {

    interface Changed {
        void changed(String str, String str2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class Editor extends LedgerScreen {
        String group;
        Button groupButton;
        final Manager manager;
        final EditText memo;
        final EditText name;
        final EditText opening;
        final Asset original;

        Editor(final Manager manager, Asset asset) {
            super(manager.activity);
            this.manager = manager;
            this.original = asset;
            this.group = asset == null ? manager.store.groups().get(0) : asset.group;
            toolbar(asset == null ? "자산추가" : "자산수정", new Runnable() { // from class: kr.co.pocketledger.AssetManager$Editor$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    AssetManager.Editor.this.dismiss();
                }
            }).getChildAt(0).setContentDescription("자산 입력 닫기");
            ScrollView scrollView = new ScrollView(this.activity);
            LinearLayout col = col();
            col.setPadding(dp(14), dp(24), dp(16), dp(24));
            scrollView.addView(col);
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            Button button = button(this.group, new Runnable() { // from class: kr.co.pocketledger.AssetManager$Editor$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    AssetManager.Editor.this.lambda$new$1(manager);
                }
            });
            this.groupButton = button;
            button.setContentDescription("자산 그룹");
            this.groupButton.setGravity(8388627);
            field(col, "그룹", this.groupButton);
            EditText input = input("자산 이름", 80, 1, true);
            this.name = input;
            field(col, "이름", input);
            EditText input2 = input("자산 금액", 13, 4098, true);
            this.opening = input2;
            MoneyInput.attach(input2, true);
            input2.setHint("0원");
            field(col, "금액", input2);
            EditText input3 = input("자산 메모", 2000, 131073, false);
            this.memo = input3;
            input3.setMaxLines(4);
            field(col, "메모", input3);
            this.positive = button("저장하기", new Runnable() { // from class: kr.co.pocketledger.AssetManager$Editor$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    AssetManager.Editor.this.save();
                }
            });
            this.positive.setTextColor(-1);
            this.positive.setTextSize(15.0f);
            this.positive.setBackground(shape(this.colors.accent, 6));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, dp(43));
            layoutParams.setMargins(0, dp(32), 0, 0);
            col.addView(this.positive, layoutParams);
            if (asset != null) {
                input.setText(asset.name);
                input2.setText(asset.opening == 0 ? "" : String.format(Locale.US, "%d", Long.valueOf(asset.opening)));
                input3.setText(asset.memo);
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$input$2(EditText editText, View view) {
            keyboard(editText);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$input$3(EditText editText, View view, boolean z) {
            if (z) {
                keyboard(editText);
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$0(Manager manager, DialogInterface dialogInterface, int i) {
            String str = manager.store.groups().get(i);
            this.group = str;
            this.groupButton.setText(str);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$1(final Manager manager) {
            hideKeyboard();
            new AlertDialog.Builder(this.activity).setTitle("그룹").setItems((CharSequence[]) manager.store.groups().toArray(new String[0]), new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.AssetManager$Editor$$ExternalSyntheticLambda3
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    AssetManager.Editor.this.lambda$new$0(manager, dialogInterface, i);
                }
            }).show();
        }

        void field(LinearLayout linearLayout, String str, View view) {
            LinearLayout row = row();
            row.addView(text(str, 14, this.colors.muted), new LinearLayout.LayoutParams(dp(62), -2));
            LinearLayout col = col();
            col.addView(view, new LinearLayout.LayoutParams(-1, dp(42)));
            divider(col);
            row.addView(col, new LinearLayout.LayoutParams(0, dp(43), 1.0f));
            linearLayout.addView(row);
        }

        EditText input(String str, int i, int i2, boolean z) {
            final EditText editText = new EditText(this.activity);
            editText.setContentDescription(str);
            editText.setHint("");
            editText.setTextColor(this.colors.ink);
            editText.setHintTextColor(this.colors.ink);
            editText.setTextSize(14.0f);
            editText.setSingleLine(z);
            editText.setInputType(i2);
            editText.setPadding(dp(10), 0, dp(4), 0);
            editText.setBackgroundColor(0);
            editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(i)});
            editText.setShowSoftInputOnFocus(true);
            editText.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.AssetManager$Editor$$ExternalSyntheticLambda4
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    AssetManager.Editor.this.lambda$input$2(editText, view);
                }
            });
            editText.setOnFocusChangeListener(new View.OnFocusChangeListener() { // from class: kr.co.pocketledger.AssetManager$Editor$$ExternalSyntheticLambda5
                @Override // android.view.View.OnFocusChangeListener
                public final void onFocusChange(View view, boolean z2) {
                    AssetManager.Editor.this.lambda$input$3(editText, view, z2);
                }
            });
            return editText;
        }

        void save() {
            EditText editText;
            String str;
            try {
                String trim = this.opening.getText().toString().trim();
                long number = trim.isEmpty() ? 0L : MoneyInput.number(trim);
                AssetStore assetStore = this.manager.store;
                Asset asset = this.original;
                Asset save = assetStore.save(asset != null ? asset.id : 0L, this.group, this.name.getText().toString(), number, this.memo.getText().toString());
                Manager manager = this.manager;
                Asset asset2 = this.original;
                manager.changed(asset2 == null ? null : asset2.name, save.name);
                this.manager.render();
                dismiss();
            } catch (SQLException unused) {
                editText = this.name;
                str = "자산을 저장하지 못했습니다";
                editText.setError(str);
            } catch (NumberFormatException unused2) {
                editText = this.opening;
                str = "금액을 확인해주세요";
                editText.setError(str);
            } catch (IllegalArgumentException e) {
                this.name.setError(e.getMessage());
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class Manager extends LedgerScreen {
        final Changed changed;
        int mode;
        final AssetStore store;

        Manager(Activity activity, LedgerDb ledgerDb, Changed changed) {
            super(activity);
            this.store = ledgerDb.assets();
            this.changed = changed;
            render();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$remove$13(Asset asset, DialogInterface dialogInterface, int i) {
            try {
                this.store.archive(asset.id);
                changed(asset.name, "");
                render();
            } catch (SQLException | IllegalArgumentException unused) {
                failure("자산을 삭제하지 못했습니다");
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$0() {
            lambda$render$12(null);
        }

        static /* synthetic */ void lambda$render$1() {
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$11(Asset asset, View view) {
            lambda$render$10(asset);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ boolean lambda$render$2(MenuItem menuItem) {
            this.mode = menuItem.getItemId();
            render();
            return true;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$3(Button button, View view) {
            PopupMenu popupMenu = new PopupMenu(this.activity, button, 8388613);
            popupMenu.getMenu().add(0, 1, 0, "순서 변경");
            popupMenu.getMenu().add(0, 2, 1, "표시/숨김");
            popupMenu.getMenu().add(0, 3, 2, "삭제");
            popupMenu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda0
                @Override // android.widget.PopupMenu.OnMenuItemClickListener
                public final boolean onMenuItemClick(MenuItem menuItem) {
                    boolean lambda$render$2;
                    lambda$render$2 = AssetManager.Manager.this.lambda$render$2(menuItem);
                    return lambda$render$2;
                }
            });
            popupMenu.show();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$4(Asset asset, View view) {
            lambda$render$12(asset);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$5(Asset asset, int i, DialogInterface dialogInterface, int i2) {
            this.store.move(asset.id, i + (i2 == 0 ? -1 : 1));
            changed(asset.name, asset.name);
            render();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$6(final Asset asset, final int i) {
            new AlertDialog.Builder(this.activity).setItems(new String[]{"위로 이동", "아래로 이동"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda5
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i2) {
                    AssetManager.Manager.this.lambda$render$5(asset, i, dialogInterface, i2);
                }
            }).show();
        }

        static /* synthetic */ boolean lambda$render$7(Asset asset, View view) {
            view.startDragAndDrop(ClipData.newPlainText("asset", asset.name), new View.DragShadowBuilder(view), asset, 0);
            return true;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ boolean lambda$render$8(String str, int i, View view, DragEvent dragEvent) {
            if (!(dragEvent.getLocalState() instanceof Asset)) {
                return false;
            }
            Asset asset = (Asset) dragEvent.getLocalState();
            if (!asset.group.equals(str)) {
                return false;
            }
            if (dragEvent.getAction() != 3) {
                return true;
            }
            this.store.move(asset.id, i);
            changed(asset.name, asset.name);
            render();
            return true;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$render$9(Asset asset, CompoundButton compoundButton, boolean z) {
            this.store.hidden(asset.id, !z);
            changed(asset.name, asset.name);
            render();
        }

        void back() {
            if (this.mode == 0) {
                dismiss();
            } else {
                this.mode = 0;
                render();
            }
        }

        void changed(String str, String str2) {
            Changed changed = this.changed;
            if (changed != null) {
                changed.changed(str, str2);
            }
        }

        /* JADX INFO: Access modifiers changed from: package-private */
        /* renamed from: edit, reason: merged with bridge method [inline-methods] */
        public void lambda$render$12(Asset asset) {
            new Editor(this, asset).show();
        }

        @Override // android.app.Dialog
        public void onBackPressed() {
            back();
        }

        /* JADX INFO: Access modifiers changed from: package-private */
        /* renamed from: remove, reason: merged with bridge method [inline-methods] */
        public void lambda$render$10(final Asset asset) {
            new AlertDialog.Builder(this.activity).setTitle("자산을 삭제할까요?").setMessage("자산 목록에서 삭제합니다. 기존 수입·지출과 이체 내역은 보존됩니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda4
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    AssetManager.Manager.this.lambda$remove$13(asset, dialogInterface, i);
                }
            }).show();
        }

        void render() {
            this.root.removeAllViews();
            LinearLayout linearLayout = toolbar("자산설정", new Runnable() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda6
                @Override // java.lang.Runnable
                public final void run() {
                    AssetManager.Manager.this.back();
                }
            });
            int i = 0;
            linearLayout.getChildAt(0).setContentDescription("자산 뒤로");
            Button button = button("＋", new Runnable() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda9
                @Override // java.lang.Runnable
                public final void run() {
                    AssetManager.Manager.this.lambda$render$0();
                }
            });
            button.setTextSize(26.0f);
            button.setContentDescription("자산 추가");
            linearLayout.addView(button, new LinearLayout.LayoutParams(dp(44), dp(42)));
            final Button icon = icon(R.drawable.ic_more_vertical, "자산 더보기", new Runnable() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    AssetManager.Manager.lambda$render$1();
                }
            });
            icon.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda11
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    AssetManager.Manager.this.lambda$render$3(icon, view);
                }
            });
            linearLayout.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(42)));
            ScrollView scrollView = new ScrollView(this.activity);
            boolean z = true;
            scrollView.setFillViewport(true);
            LinearLayout col = col();
            col.setBackgroundColor(this.colors.background);
            scrollView.addView(col);
            float f = 1.0f;
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            for (final String str : this.store.groups()) {
                ArrayList arrayList = new ArrayList();
                for (Asset asset : this.store.list(z)) {
                    if (asset.group.equals(str)) {
                        arrayList.add(asset);
                    }
                }
                if (!arrayList.isEmpty()) {
                    int i2 = 14;
                    TextView text = text(str, 14, this.colors.muted);
                    text.setGravity(80);
                    int i3 = 18;
                    text.setPadding(dp(18), i, i, dp(10));
                    col.addView(text, new LinearLayout.LayoutParams(-1, dp(50)));
                    for (int i4_ = i; i4_ < arrayList.size(); i4_++) {
                        final int i4 = i4_;
                        final Asset asset2 = (Asset) arrayList.get(i4);
                        LinearLayout row = row();
                        row.setPadding(dp(i3), i, dp(12), i);
                        row.setBackgroundColor(this.colors.surface);
                        TextView text2 = text(asset2.name + (asset2.hidden ? " (숨김)" : ""), i2, asset2.hidden ? this.colors.muted : this.colors.ink);
                        text2.setSingleLine();
                        text2.setEllipsize(TextUtils.TruncateAt.END);
                        row.addView(text2, new LinearLayout.LayoutParams(i, -2, f));
                        row.setContentDescription("자산 수정 " + asset2.name);
                        row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda12
                            @Override // android.view.View.OnClickListener
                            public final void onClick(View view) {
                                AssetManager.Manager.this.lambda$render$4(asset2, view);
                            }
                        });
                        int i5 = this.mode;
                        if (i5 == 1) {
                            Button icon2 = icon(R.drawable.ic_drag, "자산 순서 " + asset2.name, new Runnable() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda13
                                @Override // java.lang.Runnable
                                public final void run() {
                                    AssetManager.Manager.this.lambda$render$6(asset2, i4);
                                }
                            });
                            icon2.setOnLongClickListener(new View.OnLongClickListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda14
                                @Override // android.view.View.OnLongClickListener
                                public final boolean onLongClick(View view) {
                                    return AssetManager.Manager.lambda$render$7(asset2, view);
                                }
                            });
                            row.addView(icon2, new LinearLayout.LayoutParams(dp(40), -1));
                            row.setOnDragListener(new View.OnDragListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda1
                                @Override // android.view.View.OnDragListener
                                public final boolean onDrag(View view, DragEvent dragEvent) {
                                    boolean lambda$render$8;
                                    lambda$render$8 = AssetManager.Manager.this.lambda$render$8(str, i4, view, dragEvent);
                                    return lambda$render$8;
                                }
                            });
                        } else if (i5 == 2) {
                            Switch r10 = new Switch(this.activity);
                            r10.setContentDescription("자산 표시 " + asset2.name);
                            r10.setChecked(asset2.hidden ^ z);
                            r10.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda2
                                @Override // android.widget.CompoundButton.OnCheckedChangeListener
                                public final void onCheckedChanged(CompoundButton compoundButton, boolean z2) {
                                    AssetManager.Manager.this.lambda$render$9(asset2, compoundButton, z2);
                                }
                            });
                            row.addView(r10, new LinearLayout.LayoutParams(dp(52), -1));
                        } else if (i5 == 3) {
                            Button button2 = button("", new Runnable() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda3
                                @Override // java.lang.Runnable
                                public final void run() {
                                    AssetManager.Manager.this.lambda$render$10(asset2);
                                }
                            });
                            button2.setBackground(this.activity.getDrawable(R.drawable.ic_remove_category));
                            button2.setContentDescription("자산 삭제 " + asset2.name);
                            FrameLayout frameLayout = new FrameLayout(this.activity);
                            frameLayout.addView(button2, new FrameLayout.LayoutParams(dp(18), dp(18), 17));
                            row.addView(frameLayout, new LinearLayout.LayoutParams(dp(40), -1));
                            row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda7
                                @Override // android.view.View.OnClickListener
                                public final void onClick(View view) {
                                    AssetManager.Manager.this.lambda$render$11(asset2, view);
                                }
                            });
                        } else {
                            row.addView(icon(R.drawable.ic_chevron_right, "자산 상세 " + asset2.name, new Runnable() { // from class: kr.co.pocketledger.AssetManager$Manager$$ExternalSyntheticLambda8
                                @Override // java.lang.Runnable
                                public final void run() {
                                    AssetManager.Manager.this.lambda$render$12(asset2);
                                }
                            }), new LinearLayout.LayoutParams(dp(34), -1));
                        }
                        col.addView(row, new LinearLayout.LayoutParams(-1, dp(43)));
                        divider(col);
                        i = 0;
                        z = true;
                        f = 1.0f;
                        i2 = 14;
                        i3 = 18;
                    }
                }
            }
            navigation();
        }
    }

    AssetManager() {
    }

    static void show(Activity activity, LedgerDb ledgerDb, Changed changed) {
        new Manager(activity, ledgerDb, changed).show();
    }
}
