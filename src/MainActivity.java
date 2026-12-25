package com.ivvy.ds;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private final ArrayList<Uri> roms = new ArrayList<Uri>();
    private ArrayAdapter<String> names;
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        Button pick = new Button(this);
        pick.setText("Escolher pasta de jogos");
        status = new TextView(this);
        ListView list = new ListView(this);
        names = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1);
        list.setAdapter(names);
        root.addView(pick);
        root.addView(status);
        root.addView(list);
        setContentView(root);
        pick.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 1);
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int i, long id) {
                startActivity(new Intent(MainActivity.this, GameActivity.class).setData(roms.get(i)));
            }
        });
        scan();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != 1 || res != RESULT_OK || data == null) return;
        getContentResolver().takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
        getPreferences(MODE_PRIVATE).edit().putString("folder", data.getData().toString()).apply();
        scan();
    }

    private void scan() {
        names.clear();
        roms.clear();
        String saved = getPreferences(MODE_PRIVATE).getString("folder", null);
        if (saved == null) { status.setText("Nenhuma pasta selecionada."); return; }
        try {
            Uri tree = Uri.parse(saved);
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                    DocumentsContract.getTreeDocumentId(tree));
            Cursor c = getContentResolver().query(children,
                    new String[]{"document_id", "_display_name"}, null, null, null);
            while (c.moveToNext()) {
                String name = c.getString(1);
                if (!name.toLowerCase().endsWith(".nds")) continue;
                roms.add(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)));
                names.add(name);
            }
            c.close();
            status.setText(roms.size() + " jogo(s) .nds");
        } catch (Exception e) {
            status.setText("Não consegui ler a pasta. Escolha de novo.");
        }
    }
}
