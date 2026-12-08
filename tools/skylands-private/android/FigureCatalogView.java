package dev.skylands.nativeapp;

import android.app.AlertDialog;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;

/** Mobile-first, offline figure library. The native portal remains the authority in-game. */
final class FigureCatalogView extends LinearLayout {
    private final LauncherActivity activity;
    private final Runnable onImport,onSelection;
    private final TextView summary;
    private final EditText query;
    private final Spinner generation,element;
    private final CheckBox owned;
    private final GridView grid;
    private final ArrayList<Card> cards=new ArrayList<>();
    private static final class Tile extends LinearLayout {
        final ImageView art;final TextView text;
        Tile(Activity a,int height){
            super(a);setOrientation(VERTICAL);
            art=new ImageView(a);art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            text=new TextView(a);text.setTextSize(13);text.setGravity(Gravity.CENTER);
            text.setMaxLines(4);
            addView(art,new LayoutParams(-1,0,1));addView(text,new LayoutParams(-1,-2));
            setLayoutParams(new AbsListView.LayoutParams(-1,height));
        }
    }
    private final Map<Integer,List<String>> files=new HashMap<>();
    private final ArrayList<String> other=new ArrayList<>();
    private final int[] colors={0xff76b9d7,0xffc6975c,0xffe87952,0xff54a7ef,0xffbc8df0,0xffefbb58,0xff71c98a,0xff9db7a1,0xfff7e7a5,0xffaa9bbf,0xfff0f0f0};
    private static final class Card {
        final FigureCatalog.Entry entry;final List<String> names;final String unknown;
        Card(FigureCatalog.Entry e,List<String> n,String u){entry=e;names=n;unknown=u;}
        String name(){return entry==null?unknown:entry.name;}
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String text,int size,int color){
        TextView v=new TextView(activity);v.setText(text);v.setTextSize(size);v.setTextColor(color);return v;
    }
    private Button button(String text,Runnable action){
        Button b=new Button(activity);b.setText(text);b.setOnClickListener(v->action.run());return b;
    }
    private Spinner spinner(String first,String[] values){
        ArrayList<String> choices=new ArrayList<>();choices.add(first);Collections.addAll(choices,values);
        Spinner s=new Spinner(activity);ArrayAdapter<String> a=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,choices);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setContentDescription(first);return s;
    }
    FigureCatalogView(LauncherActivity a,Runnable importAction,Runnable selectionAction){
        super(a);activity=a;onImport=importAction;onSelection=selectionAction;
        setOrientation(VERTICAL);setPadding(dp(12),dp(8),dp(12),dp(8));setBackgroundColor(0xff14181f);
        TextView title=label("Skylanders",25,Color.WHITE);title.setTypeface(null,Typeface.BOLD);addView(title);
        summary=label("",13,0xffd3dfed);addView(summary);
        LinearLayout controls=new LinearLayout(a);controls.setOrientation(HORIZONTAL);
        controls.addView(button("Importar figura",onImport),new LayoutParams(0,dp(50),1));
        controls.addView(button("Limpar portal",()->{
            FigureLibrary.select(activity,"");FigureLibrary.selectTrap(activity,"");onSelection.run();refresh();
        }),new LayoutParams(0,dp(50),1));addView(controls);
        query=new EditText(a);query.setSingleLine(true);query.setHint("Buscar Skylander");query.setTextColor(Color.WHITE);
        query.setHintTextColor(0xffb3bfce);query.setTextSize(16);addView(query,new LayoutParams(-1,dp(46)));
        LinearLayout filters=new LinearLayout(a);filters.setOrientation(HORIZONTAL);filters.setBackgroundColor(0xff344153);
        generation=spinner("Todas as gerações",FigureCatalog.GROUPS);
        element=spinner("Todos os elementos",FigureCatalog.ELEMENTS);
        filters.addView(generation,new LayoutParams(0,dp(48),1));filters.addView(element,new LayoutParams(0,dp(48),1));addView(filters);
        owned=new CheckBox(a);owned.setText("Somente disponíveis");owned.setTextColor(Color.WHITE);addView(owned);
        grid=new GridView(a);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(148));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setVerticalSpacing(dp(8));grid.setHorizontalSpacing(dp(8));
        grid.setClipToPadding(false);grid.setPadding(0,dp(4),0,dp(8));
        addView(grid,new LayoutParams(-1,0,1));
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return cards.size();}
            public Object getItem(int p){return cards.get(p);}
            public long getItemId(int p){return p;}
            public View getView(int p,View recycled,ViewGroup parent){
                Card c=cards.get(p);boolean available=!c.names.isEmpty(),active=c.names.contains(FigureLibrary.selected(activity))||c.names.contains(FigureLibrary.selectedTrap(activity));
                Tile v=recycled instanceof Tile?(Tile)recycled:new Tile(activity,dp(184));
                v.setPadding(dp(6),dp(6),dp(6),dp(6));
                FigureArtwork.Picture picture=null;
                if(c.entry!=null){
                    int variant=FigureArtwork.defaultVariant(c.entry.id);
                    if(available)try{variant=FigureCatalog.variant(FigureLibrary.resolve(activity,c.names.get(0)));}catch(Exception ignored){}
                    picture=FigureArtwork.get(activity,c.entry.id,variant,false);
                }
                v.art.setImageBitmap(picture==null?null:picture.bitmap);
                v.art.setVisibility(picture==null?View.GONE:View.VISIBLE);
                v.text.setGravity(picture==null?Gravity.CENTER:Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
                int accent=c.entry==null?0xff8c99aa:colors[c.entry.element];
                GradientDrawable background=new GradientDrawable();background.setCornerRadius(dp(12));background.setColor(active?0xff29494a:0xff242e3b);
                background.setStroke(dp(active?2:1),available?accent:0xff455362);v.setBackground(background);
                v.text.setTextColor(available?Color.WHITE:0xffb3bfce);
                String type=c.entry==null?"Não catalogado":c.entry.elementName()+" • "+c.entry.groupName();
                String state=active?"NO PORTAL":available?c.names.size()+" disponível(is)":"Criar figura";
                v.text.setText(c.name()+"\n"+type+"\n"+state);
                v.setContentDescription(v.text.getText());return v;
            }
        });
        grid.setOnItemClickListener((p,v,pos,id)->choose(cards.get(pos)));
        AdapterView.OnItemSelectedListener change=new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){filter();}
            public void onNothingSelected(AdapterView<?> p){}
        };
        generation.setOnItemSelectedListener(change);element.setOnItemSelectedListener(change);
        owned.setOnCheckedChangeListener((v,b)->filter());
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter();}
            public void afterTextChanged(Editable e){}
        });
        refresh();
    }
    void refresh(){
        files.clear();other.clear();
        for(String name:FigureLibrary.listAll(activity)){
            try{
                File f=FigureLibrary.resolve(activity,name);int id=FigureCatalog.id(f);
                if(FigureCatalog.lowerHalf(id))continue;
                if(FigureCatalog.find(id)==null)other.add(name);
                else files.computeIfAbsent(id,k->new ArrayList<>()).add(name);
            }catch(Exception ignored){other.add(name);}
        }
        filter();
    }
    private String display(String name){
        if(name.isEmpty())return "vazio";
        try{FigureCatalog.Entry e=FigureCatalog.find(FigureCatalog.id(FigureLibrary.resolve(activity,name)));if(e==null&&FigureCatalog.lowerHalf(FigureCatalog.id(FigureLibrary.resolve(activity,name))))e=FigureCatalog.find(FigureCatalog.id(FigureLibrary.resolve(activity,name))+1000);return e==null?name:e.name;}catch(Exception ex){return "indisponível";}
    }
    private void filter(){
        if(grid==null||grid.getAdapter()==null)return;
        String search=query.getText().toString().trim().toLowerCase(Locale.ROOT);
        int g=generation.getSelectedItemPosition()-1,e=element.getSelectedItemPosition()-1;
        cards.clear();
        for(FigureCatalog.Entry entry:FigureCatalog.all()){
            List<String> n=files.get(entry.id);if(n==null)n=Collections.emptyList();
            if((g>=0&&entry.group!=g)||(e>=0&&entry.element!=e)||(owned.isChecked()&&n.isEmpty()))continue;
            if(!entry.name.toLowerCase(Locale.ROOT).contains(search)&&!entry.elementName().toLowerCase(Locale.ROOT).contains(search)&&!n.toString().toLowerCase(Locale.ROOT).contains(search))continue;
            cards.add(new Card(entry,n,null));
        }
        if(g<0&&e<0)for(String n:other)if(n.toLowerCase(Locale.ROOT).contains(search))cards.add(new Card(null,Collections.singletonList(n),n));
        ((BaseAdapter)grid.getAdapter()).notifyDataSetChanged();
        summary.setText("Figura: "+display(FigureLibrary.selected(activity))+(FigureLibrary.selectedBottom(activity).isEmpty()?"":" + "+display(FigureLibrary.selectedBottom(activity)))+"  |  Armadilha: "+display(FigureLibrary.selectedTrap(activity))+"\n"+cards.size()+" resultados • Toque para selecionar");
    }
    private void equip(FigureCatalog.Entry entry,String file){
        if(entry.trap())FigureLibrary.selectTrap(activity,file);else FigureLibrary.select(activity,file);
        onSelection.run();refresh();
    }
    private void error(Exception ex){
        Toast.makeText(activity,"Não foi possível salvar: "+ex.getMessage(),Toast.LENGTH_LONG).show();
    }
    private void create(FigureCatalog.Entry entry){
        List<FigureVersions.Version> vs=FigureVersions.forId(entry.id);
        if(vs.isEmpty()){Toast.makeText(activity,"Sem versão validada no catálogo",Toast.LENGTH_SHORT).show();return;}
        String[] labels=new String[vs.size()];for(int i=0;i<labels.length;i++)labels[i]=vs.get(i).toString();
        new AlertDialog.Builder(activity).setTitle("Criar "+entry.name).setItems(labels,(d,w)->{
            try{equip(entry,FigureLibrary.findOrCreate(activity,vs.get(w)));}catch(Exception ex){error(ex);}
        }).setNegativeButton("Cancelar",null).show();
    }
    private void choose(Card c){
        if(c.entry==null){
            new AlertDialog.Builder(activity).setTitle(c.name()).setMessage("ID não catalogado. Use o menu PORTAL no jogo.").setPositiveButton("OK",null).show();return;
        }
        if(c.entry.id>=2000&&c.entry.id<=2015){buildSwap(c.entry.id);return;}
        String[] labels=new String[c.names.size()+1];
        for(int i=0;i<c.names.size();i++){
            String name=c.names.get(i);
            try{labels[i]=name+" • variante "+FigureCatalog.variant(FigureLibrary.resolve(activity,name));}
            catch(Exception e){labels[i]=name;}
        }
        labels[labels.length-1]="Criar / escolher versão";
        new AlertDialog.Builder(activity).setTitle(c.name()).setItems(labels,(d,w)->{
            if(w==c.names.size())create(c.entry);else equip(c.entry,c.names.get(w));
        }).setNegativeButton("Cancelar",null).show();
    }
    private void buildSwap(int initial){
        LinearLayout body=new LinearLayout(activity);body.setOrientation(VERTICAL);body.setPadding(dp(16),dp(8),dp(16),dp(8));
        String[] names=new String[16];for(int i=0;i<16;i++)names[i]=FigureCatalog.find(2000+i).name;
        Spinner top=new Spinner(activity),bottom=new Spinner(activity);
        ArrayAdapter<String> a=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,names);
        top.setAdapter(a);bottom.setAdapter(a);top.setSelection(initial-2000);bottom.setSelection(initial-2000);
        TextView combo=label("",22,Color.WHITE);combo.setGravity(Gravity.CENTER);
        SwapPreview preview=new SwapPreview(activity);
        body.setBackgroundColor(0xff14181f);body.addView(label("Metade superior",14,Color.WHITE));body.addView(top);
        body.addView(label("Metade inferior",14,Color.WHITE));body.addView(bottom);body.addView(combo);
        body.addView(preview,new LayoutParams(-1,dp(170)));
        TextView info=label("Prévia usa Splash Arts locais quando disponíveis; sem elas mostra as metades por elemento. O progresso é salvo por metade.",12,0xffb3bfce);
        body.addView(info);
        Runnable update=()->{
            int t=top.getSelectedItemPosition(),b=bottom.getSelectedItemPosition();
            if(t<0||b<0)return;
            String first=names[t].substring(0,names[t].indexOf(' ')),last=names[b].substring(names[b].indexOf(' ')+1);
            combo.setText(first+" "+last);
            preview.setPair(2000+t,2000+b,colors[FigureCatalog.find(2000+t).element],colors[FigureCatalog.find(2000+b).element]);
        };
        AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){update.run();}
            public void onNothingSelected(AdapterView<?> p){}
        };
        top.setOnItemSelectedListener(listener);bottom.setOnItemSelectedListener(listener);update.run();
        new AlertDialog.Builder(activity).setTitle("SWAP Force").setView(body)
            .setNegativeButton("Cancelar",null).setPositiveButton("Preparar para o portal",(d,w)->{
                try{
                    String t=FigureLibrary.findOrCreate(activity,FigureVersions.base(2000+top.getSelectedItemPosition(),8192));
                    String b=FigureLibrary.findOrCreate(activity,FigureVersions.base(1000+bottom.getSelectedItemPosition(),8192));
                    FigureLibrary.selectPair(activity,t,b);onSelection.run();refresh();
                }catch(Exception ex){error(ex);}
            }).show();
    }
}
