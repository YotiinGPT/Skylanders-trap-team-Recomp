package dev.skylands.nativeapp;

import java.io.*;
import java.util.*;

/** Read-only identity catalog. No figure binaries, keys, or game assets are bundled.
 * Base character IDs: https://github.com/Texthead1/Skylander-IDs
 * Clear header offsets: https://github.com/viraya/flipper-skylanders-emulator
 * Variants are grouped by character ID; identifying a header is not validation in-game.
 */
final class FigureCatalog {
    static final String[] ELEMENTS={"Ar","Terra","Fogo","Água","Magia","Tecnologia","Vida","Morto-vivo","Luz","Trevas","Kaos"};
    static final String[] GROUPS={"Trap Masters","Trap Team","Minis","SWAP Force","Giants","Spyro's Adventure","Armadilhas"};
    static final class Entry {
        final int id,element,group;
        final String name;
        Entry(int id,String name,int element,int group){this.id=id;this.name=name;this.element=element;this.group=group;}
        String elementName(){return ELEMENTS[element];}
        String groupName(){return GROUPS[group];}
        boolean trap(){return group==6;}
    }
    private static final Map<Integer,Entry> entries=new LinkedHashMap<>();
    private static void add(int id,String name,int element,int group){
        if(entries.put(id,new Entry(id,name,element,group))!=null)throw new IllegalStateException("Duplicate ID "+id);
    }
    private static void series(int start,int element,int group,String... names){
        for(int i=0;i<names.length;i++)add(start+i,names[i],element,group);
    }
    static {
        // Trap Masters first: 2 per original element, 1 each for Light and Dark.
        String[][] masters={{"Gusto","Thunderbolt"},{"Wallop","Head Rush"},{"Wildfire","Ka-Boom"},{"Snap Shot","Lob-Star"},{"Blastermind","Enigma"},{"Jawbreaker","Gearshift"},{"Bushwhack","Tuff Luck"},{"Krypt King","Short Cut"},{"Knight Light"},{"Knight Mare"}};
        for(int e=0;e<8;e++)series(450+4*e,e,0,masters[e]);
        add(482,"Knight Light",8,0);add(484,"Knight Mare",9,0);
        String[][] core={{"Fling Kong","Blades"},{"Fist Bump","Rocky Roll"},{"Trail Blazer","Torch"},{"Flip Wreck","Echo"},{"Déjà Vu","Cobra Cadabra"},{"Chopper","Tread Head"},{"Food Fight","High Five"},{"Bat Spin","Funny Bone"}};
        for(int e=0;e<8;e++)series(452+4*e,e,1,core[e]);
        add(483,"Spotlight",8,1);add(485,"Blackout",9,1);
        add(502,"Bop",1,2);add(503,"Spry",4,2);add(504,"Hijinx",7,2);add(505,"Terrabite",1,2);
        add(506,"Breeze",0,2);add(507,"Weeruptor",2,2);add(508,"Pet-Vac",0,2);add(509,"Small Fry",2,2);
        add(510,"Drobit",5,2);add(511,"Gill Runt",3,2);add(519,"Trigger Snappy",5,2);add(526,"Whisper Elf",6,2);
        add(540,"Barkley",6,2);add(541,"Thumpling",3,2);add(542,"Mini-Jini",4,2);add(543,"Eye-Small",7,2);
        String[] swap={"Boom Jet","Free Ranger","Rubble Rouser","Doom Stone","Blast Zone","Fire Kraken","Stink Bomb","Grilla Drilla","Hoot Loop","Trap Shadow","Magna Charge","Spy Rise","Night Shift","Rattle Shake","Freeze Blade","Wash Buckler"};
        int[] se={0,0,1,1,2,2,6,6,4,4,5,5,7,7,3,3};
        // SWAP upper-half identity only; lower-half pairing is not implemented here.
        for(int i=0;i<swap.length;i++)add(2000+i,swap[i],se[i],3);
        String[] sc={"Scratch","Pop Thorn","Slobber Tooth","Scorp","Fryno","Smolderdash","Bumble Blast","Zoo Lou","Dune Bug","Star Strike","Countdown","Wind-Up","Roller Brawl","Grim Creeper","Rip Tide","Punk Shock"};
        for(int i=0;i<sc.length;i++)add(3000+i,sc[i],se[i],3);
        String[] giants={"Jet-Vac","Swarm","Crusher","Flashwing","Hot Head","Hot Dog","Chill","Thumpback","Pop Fizz","Ninjini","Bouncer","Sprocket","Tree Rex","Shroomboom","Eye-Brawl","Fright Rider"};
        for(int i=0;i<giants.length;i++)add(100+i,giants[i],i/2,4);
        String[] ssa={"Whirlwind","Sonic Boom","Warnado","Lightning Rod","Bash","Terrafin","Dino-Rang","Prism Break","Sunburn","Eruptor","Ignitor","Flameslinger","Zap","Wham-Shell","Gill Grunt","Slam Bam","Spyro","Voodood","Double Trouble","Trigger Happy","Drobot","Drill Sergeant","Boomer","Wrecking Ball","Camo","Zook","Stealth Elf","Stump Smash","Dark Spyro","Hex","Chop Chop","Ghost Roaster","Cynder"};
        for(int i=0;i<ssa.length;i++){
            int e=i<16?i/4:(i==16||i==17||i==18||i==23||i==28)?4:i<=22?5:i<=27?6:7;
            add(i,ssa[i],e,5);
        }
        add(404,"Legendary Bash",1,5);add(416,"Legendary Spyro",4,5);add(419,"Legendary Trigger Happy",5,5);add(430,"Legendary Chop Chop",7,5);
        int[] te={4,3,0,7,5,2,1,6,9,8,10};
        for(int i=0;i<te.length;i++)add(210+i,"Armadilha de "+ELEMENTS[te[i]],te[i],6);
    }
    static Entry find(int id){return entries.get(id);}
    static Collection<Entry> all(){return Collections.unmodifiableCollection(entries.values());}
    static boolean lowerHalf(int id){return id>=1000&&id<=1015;}
    static int word(byte[] data,int offset){return (data[offset]&255)|((data[offset+1]&255)<<8);}
    static int id(File file)throws IOException{
        if(file==null||!file.isFile()||file.length()!=1024)throw new IOException("Tamanho de figura inválido");
        byte[] h=new byte[32];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(h);}
        return word(h,16);
    }
    static int variant(File file)throws IOException{
        byte[] h=new byte[32];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(h);}
        return word(h,28);
    }
    static boolean isTrap(File file){try{Entry e=find(id(file));return e!=null&&e.trap();}catch(IOException e){return false;}}
}
