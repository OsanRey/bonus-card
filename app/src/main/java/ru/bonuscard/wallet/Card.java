package ru.bonuscard.wallet;

import java.util.*;

/** Immutable record; deleted records remain as tombstones for offline devices. */
public final class Card {
    public final String id, name, code, format, revision, pin, color;
    public final long updated;
    public final long position, orderUpdated;
    public final String orderRevision;
    public final boolean favorite, deleted;
    public final CardAppearance appearance;

    public Card(String id, String name, String code, String format, long updated,
                String revision, boolean favorite, boolean deleted) {
        this(id, name, code, format, updated, revision, favorite, deleted, "");
    }

    public Card(String id, String name, String code, String format, long updated,
                String revision, boolean favorite, boolean deleted, String pin) {
        this(id,name,code,format,updated,revision,favorite,deleted,pin,Long.MAX_VALUE,0,"");
    }
    public Card(String id, String name, String code, String format, long updated,
                String revision, boolean favorite, boolean deleted, String pin,
                long position,long orderUpdated,String orderRevision) {
        this(id,name,code,format,updated,revision,favorite,deleted,pin,position,orderUpdated,orderRevision,"");
    }
    public Card(String id, String name, String code, String format, long updated,
                String revision, boolean favorite, boolean deleted, String pin,
                long position,long orderUpdated,String orderRevision,String color) {
        this(id,name,code,format,updated,revision,favorite,deleted,pin,position,orderUpdated,orderRevision,color,CardAppearance.DEFAULT);
    }
    public Card(String id, String name, String code, String format, long updated,
                String revision, boolean favorite, boolean deleted, String pin,
                long position,long orderUpdated,String orderRevision,String color,CardAppearance appearance) {
        if (id == null || id.trim().isEmpty() || name == null || name.trim().isEmpty() || code == null || code.trim().isEmpty()
                || format == null || revision == null || revision.trim().isEmpty() || pin == null || updated < 0
                || position<0 || orderUpdated<0 || orderRevision==null || color==null || appearance==null)
            throw new IllegalArgumentException("Некорректная карта");
        this.id = id; this.name = name; this.code = code; this.format = format;
        this.updated = updated; this.revision = revision; this.favorite = favorite; this.deleted = deleted;
        this.pin = pin;
        this.position=position;this.orderUpdated=orderUpdated;this.orderRevision=orderRevision;
        this.color=HexColor.normalize(color);
        this.appearance=appearance;
    }

    public Card change(String name, String code, String format, boolean favorite, boolean deleted) {
        return change(name, code, format, favorite, deleted, pin);
    }
    public Card change(String name, String code, String format, boolean favorite, boolean deleted, String pin) {
        return change(name,code,format,favorite,deleted,pin,color);
    }
    public Card change(String name, String code, String format, boolean favorite, boolean deleted, String pin,String color) {
        return change(name,code,format,favorite,deleted,pin,color,appearance);
    }
    public Card change(String name, String code, String format, boolean favorite, boolean deleted, String pin,String color,CardAppearance appearance) {
        return new Card(id, name, code, format, Math.max(System.currentTimeMillis(), updated + 1),
                UUID.randomUUID().toString(), favorite, deleted, pin,position,orderUpdated,orderRevision,color,appearance);
    }

    public static List<Card> merge(Collection<Card> first, Collection<Card> second) {
        Map<String, Card> result = new TreeMap<>();
        for (Collection<Card> group : Arrays.asList(first, second)) for (Card candidate : group) {
            Card old = result.get(candidate.id);
            if(old==null){result.put(candidate.id,candidate);continue;}
            Card content=compare(candidate,old)>0?candidate:old;
            int orderCompare=Long.compare(candidate.orderUpdated,old.orderUpdated);
            if(orderCompare==0)orderCompare=candidate.orderRevision.compareTo(old.orderRevision);
            Card order=orderCompare>0?candidate:old;
            CardAppearance appearance=CardAppearance.mergeImages(content.appearance,candidate.appearance,old.appearance);
            result.put(candidate.id,content.position==order.position&&content.orderUpdated==order.orderUpdated
                    &&content.orderRevision.equals(order.orderRevision)&&appearance==content.appearance?content:
                    new Card(content.id,content.name,content.code,content.format,content.updated,content.revision,
                            content.favorite,content.deleted,content.pin,order.position,order.orderUpdated,order.orderRevision,content.color,appearance));
        }
        return new ArrayList<>(result.values());
    }

    public static List<Card> ordered(Collection<Card> cards){
        List<Card> result=new ArrayList<>();for(Card card:cards)if(!card.deleted)result.add(card);
        result.sort(Comparator.comparingLong((Card card)->card.position)
                .thenComparing(card->!card.favorite).thenComparing(card->card.name.toLowerCase(Locale.ROOT)).thenComparing(card->card.id));
        return result;
    }
    /** Reorder only selected cards, keeping filtered-out cards in their existing slots. */
    public static List<Card> reorder(Collection<Card> cards,List<String> orderedIds){
        Set<String> selected=new HashSet<>(orderedIds);
        if(selected.size()!=orderedIds.size())throw new IllegalArgumentException("Повторяющиеся карты");
        List<Card> active=ordered(cards);Map<String,Card> byId=new HashMap<>();
        long timestamp=System.currentTimeMillis();
        for(Card card:cards){byId.put(card.id,card);timestamp=Math.max(timestamp,card.orderUpdated+1);}
        for(String id:orderedIds)if(!byId.containsKey(id)||byId.get(id).deleted)throw new IllegalArgumentException("Карта не найдена");
        int next=0;for(int i=0;i<active.size();i++)if(selected.contains(active.get(i).id))active.set(i,byId.get(orderedIds.get(next++)));
        String revision=UUID.randomUUID().toString();Map<String,Card> ranked=new HashMap<>();
        for(int i=0;i<active.size();i++){
            Card c=active.get(i);ranked.put(c.id,new Card(c.id,c.name,c.code,c.format,c.updated,c.revision,
                    c.favorite,c.deleted,c.pin,i,timestamp,revision,c.color,c.appearance));
        }
        List<Card> result=new ArrayList<>();for(Card card:cards)result.add(ranked.containsKey(card.id)?ranked.get(card.id):card);
        return result;
    }

    private static int compare(Card a, Card b) {
        int c = Long.compare(a.updated, b.updated);
        if (c == 0) c = a.revision.compareTo(b.revision);
        return c;
    }
}
