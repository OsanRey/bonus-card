package ru.bonuscard.wallet;

import java.util.*;

public final class CardMergeTest {
    private static int checks;
    private static Card card(String id, long time, String revision, boolean deleted) {
        return new Card(id,"Магазин","1234567890","CODE_128",time,revision,false,deleted);
    }
    private static List<Card> of(Card... cards) { return Arrays.asList(cards); }
    private static String signature(List<Card> cards) {
        StringBuilder result=new StringBuilder(); for(Card c:cards)result.append(c.id).append(c.updated).append(c.revision).append(c.deleted).append(c.position).append(c.orderUpdated).append(c.orderRevision).append(c.color).append(c.pin); return result.toString();
    }
    private static void check(boolean value, String message) { checks++; if(!value)throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        Card old=card("one",10,"a",false), edited=card("one",20,"b",false), deleted=card("one",30,"c",true), second=card("two",15,"d",false);
        check(Card.merge(of(old),of(edited)).get(0)==edited,"Newer edit wins");
        check(Card.merge(of(deleted),of(old)).get(0).deleted,"Stale phone must not resurrect deletion");
        check(Card.merge(of(old),of(second)).size()==2,"Independent additions survive");
        Card a=card("one",20,"aa",false),b=card("one",20,"bb",true);
        check(signature(Card.merge(of(a),of(b))).equals(signature(Card.merge(of(b),of(a)))),"Equal timestamps converge");
        List<Card> left=of(old,second),right=of(deleted,a);
        check(signature(Card.merge(left,right)).equals(signature(Card.merge(right,left))),"Merge commutes");
        check(signature(Card.merge(left,left)).equals(signature(Card.merge(Collections.emptyList(),left))),"Merge is idempotent");
        check(signature(Card.merge(Card.merge(left,right),of(edited))).equals(signature(Card.merge(left,Card.merge(right,of(edited))))),"Merge is associative");
        Card future=card("future",System.currentTimeMillis()+100000,"a",false);
        check(future.change("Другой","111","CODE_128",true,false).updated>future.updated,"Local edit advances even if clock moved back");
        List<Card> phoneA=Card.merge(left,right),phoneB=Card.merge(right,phoneA);
        check(signature(phoneA).equals(signature(phoneB)),"Phones converge after exchanging snapshots");
        boolean rejected=false;try{card("",1,"a",false);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"Invalid backup record rejected");
        check("hello".equals(Http.read(new java.io.ByteArrayInputStream("hello".getBytes(java.nio.charset.StandardCharsets.UTF_8)))),"HTTP reads content");
        rejected=false;try{Http.read(new java.io.ByteArrayInputStream(new byte[8*1024*1024+1]));}catch(java.io.IOException e){rejected=true;}
        check(rejected,"Oversized downloads rejected");
        Card withPin=new Card("pin","Карта","123","CODE_128",10,"a",false,false,"0012");
        check("0012".equals(withPin.pin),"PIN retains leading zeros");
        check("0012".equals(withPin.change("Новое имя","123","CODE_128",true,false).pin),"Non-PIN edits preserve PIN");
        check("0012".equals(withPin.change("Карта","123","CODE_128",false,true).pin),"Deletion retains PIN in tombstone");
        Card newPin=withPin.change("Карта","123","CODE_128",false,false,"0099");
        check("0099".equals(Card.merge(of(withPin),of(newPin)).get(0).pin),"PIN change syncs to another device");
        check(newPin.change("Карта","123","CODE_128",false,false,"").pin.isEmpty(),"PIN can be removed");
        check(old.pin.isEmpty(),"Legacy cards have no PIN");
        Card color=withPin.change("Карта","123","CODE_128",false,false,"0012","#abc");
        check("#AABBCC".equals(color.color),"Short HEX expands and normalizes");
        check("#AABBCC".equals(color.change("Карта","123","CODE_128",true,false).color),"Non-color edits preserve color");
        check(HexColor.foreground(0xff000000)==0xffffffff,"Black cards use white text");
        check(HexColor.foreground(0xffffffff)==0xff000000,"White cards use black text");
        check("#315B49".equals(HexColor.normalize("315b49")),"HEX accepts missing hash");
        check("".equals(HexColor.normalize("")),"Default theme color is supported");
        rejected=false;try{HexColor.normalize("#nothex");}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"Invalid HEX rejected");
        Card first=card("a",10,"a",false),middle=card("b",10,"b",false),last=card("c",10,"c",false);
        List<Card> initial=of(first,middle,last);
        List<Card> reordered=Card.reorder(initial,Arrays.asList("c","a","b"));
        check(Card.ordered(reordered).get(0).id.equals("c"),"Manual order applies");
        check(Card.ordered(Card.merge(initial,reordered)).get(0).id.equals("c"),"Old snapshots cannot undo manual order");
        Card contentEdit=first.change("Новое имя","999","CODE_128",true,false,"0042","#315B49");
        List<Card> both=Card.merge(reordered,of(contentEdit));
        Card mergedFirst=both.stream().filter(c->c.id.equals("a")).findFirst().get();
        check(mergedFirst.position==1&&mergedFirst.code.equals("999")&&mergedFirst.pin.equals("0042")&&mergedFirst.color.equals("#315B49"),"Content edits and order merge independently");
        List<Card> filtered=Card.reorder(initial,Arrays.asList("c","a"));
        List<Card> filteredOrder=Card.ordered(filtered);
        check(filteredOrder.get(0).id.equals("c")&&filteredOrder.get(1).id.equals("b")&&filteredOrder.get(2).id.equals("a"),"Filtered drag keeps hidden card slots");
        check(Card.ordered(Card.merge(reordered,of(card("new",20,"n",false)))).get(3).id.equals("new"),"New cards append after manually sorted cards");
        check(Card.reorder(of(color),Collections.singletonList(color.id)).get(0).color.equals("#AABBCC"),"Reordering preserves card color");
        List<Card> secondOrder=Card.reorder(reordered,Arrays.asList("b","a","c"));
        check(Card.ordered(Card.merge(reordered,secondOrder)).get(0).id.equals("b"),"Later reorder wins");
        check(signature(Card.merge(reordered,secondOrder)).equals(signature(Card.merge(secondOrder,reordered))),"Order merge converges regardless of exchange direction");
        rejected=false;try{Card.reorder(initial,Arrays.asList("a","a"));}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"Duplicate drag IDs rejected");
        CardAppearance.Builder style=new CardAppearance.Builder();style.role=1;style.image="dGVzdA==";style.showName=false;style.showNumber=false;
        style.focusX=25;style.zoom=140;style.textColor="#fed";
        Card artwork=color.change(color.name,color.code,color.format,false,false,color.pin,color.color,style.build());
        check(!artwork.appearance.showName&&artwork.appearance.focusX==25,"Custom artwork settings are retained");
        check(artwork.change("Новое название",artwork.code,artwork.format,false,false).appearance==artwork.appearance,"Editing card data preserves artwork");
        check(Card.reorder(of(artwork),Collections.singletonList(artwork.id)).get(0).appearance==artwork.appearance,"Reordering preserves native image and appearance");
        check(Card.merge(of(color),of(artwork)).get(0).appearance.image.equals("dGVzdA=="),"Appearance content merges across devices");
        check("#FFEEDD".equals(artwork.appearance.textColor),"Custom text color is normalized");
        rejected=false;try{CardAppearance.Builder invalid=new CardAppearance.Builder();invalid.zoom=20;invalid.build();}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"Invalid image geometry rejected");
        CardAppearance.Builder regular=new CardAppearance.Builder(style.build());
        regular.regularImage=new CardAppearance.ImageVariant("cmVndWxhcg==",1,0,100,"r");
        CardAppearance.Builder grid=new CardAppearance.Builder(style.build());
        grid.gridImage=new CardAppearance.ImageVariant("Z3JpZA==",1,1,101,"g");
        Card phoneRegular=color.change(color.name,color.code,color.format,false,false,color.pin,color.color,regular.build());
        Card phoneGrid=phoneRegular.change(color.name,color.code,color.format,false,false,color.pin,color.color,grid.build());
        Card combined=Card.merge(of(phoneRegular),of(phoneGrid)).get(0);
        check(combined.appearance.forMode(0).image.equals("cmVndWxhcg=="),"Concurrent regular crop survives newer grid edit");
        check(combined.appearance.forMode(2).image.equals("Z3JpZA=="),"Grid uses its own image");
        check(combined.appearance.forMode(1).image.equals(style.image),"Unconfigured mode retains legacy image");
        Card reverse=Card.merge(of(phoneGrid),of(phoneRegular)).get(0);
        check(!CardAppearance.imagesDiffer(combined.appearance,reverse.appearance),"Per-mode merge commutes");
        CardAppearance.Builder cleared=new CardAppearance.Builder(combined.appearance);
        cleared.gridImage=new CardAppearance.ImageVariant("",0,0,102,"clear");
        Card removed=combined.change(combined.name,combined.code,combined.format,false,false,combined.pin,combined.color,cleared.build());
        Card recovered=Card.merge(of(removed),of(phoneGrid)).get(0);
        check(recovered.appearance.forMode(2).image.isEmpty(),"Cleared image masks legacy fallback and old cloud variant");
        check(recovered.appearance.forMode(0).image.equals("cmVndWxhcg=="),"Clearing grid preserves regular crop");
        check(Card.merge(of(combined),of(combined)).get(0)==combined,"Merged artwork is idempotent");
        CardAppearance.Builder hiddenStyle=new CardAppearance.Builder();hiddenStyle.showName=false;hiddenStyle.showNumber=false;hiddenStyle.showFormat=false;hiddenStyle.textColor="#ABCDEF";
        CardAppearance.Builder perLayout=new CardAppearance.Builder(combined.appearance);
        perLayout.gridImage=new CardAppearance.ImageVariant("Z3JpZA==",1,0,200,"grid-style",hiddenStyle.build(),"#123456");
        CardAppearance isolated=perLayout.build();
        check(!isolated.forMode(2).showName&&isolated.forMode(0).showName==combined.appearance.forMode(0).showName,"Grid visibility does not affect regular view");
        check(isolated.colorForMode(2,"#FFFFFF").equals("#123456")&&isolated.colorForMode(0,"#FFFFFF").equals("#FFFFFF"),"Background color belongs to active layout");
        check(isolated.forMode(2).textColor.equals("#ABCDEF")&&isolated.forMode(1).textColor.equals(combined.appearance.textColor),"Text color belongs to active layout");
        check(isolated.gridImage.style.image.isEmpty()&&isolated.gridImage.style.gridImage==null,"Style snapshot does not duplicate image assets");
        CardAppearance.Builder otherLayout=new CardAppearance.Builder(combined.appearance);
        otherLayout.compactImage=new CardAppearance.ImageVariant("",0,0,201,"compact-style",CardAppearance.DEFAULT,"#987654");
        CardAppearance bothStyles=CardAppearance.mergeImages(otherLayout.build(),isolated,otherLayout.build());
        check(!bothStyles.forMode(2).showName&&bothStyles.colorForMode(1,"").equals("#987654"),"Concurrent changes to different layout styles both survive");
        System.out.println("PASS: "+checks+" checks");
    }
}
