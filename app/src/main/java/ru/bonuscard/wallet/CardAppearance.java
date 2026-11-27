package ru.bonuscard.wallet;

/** Immutable, portable artwork. The selected source pixels are saved as lossless PNG. */
public final class CardAppearance {
    public static final int MAX_IMAGE_BYTES=1536*1024;
    public static final CardAppearance DEFAULT=new Builder().build();
    public final String image,textColor;
    public final int role,fit,focusX,focusY,zoom,opacity,shade,fontSize,cornerRadius,alignment;
    public final boolean logoRight,showName,showNumber,showFormat;
    public final ImageVariant regularImage,compactImage,gridImage;
    public static final class ImageVariant {
        public final String image,revision;
        public final int role,fit;
        public final long updated;
        public final CardAppearance style;
        public final String color;
        public ImageVariant(String image,int role,int fit,long updated,String revision){
            this(image,role,fit,updated,revision,null,"");
        }
        public ImageVariant(String image,int role,int fit,long updated,String revision,CardAppearance style,String color){
            if(image==null||image.length()>((MAX_IMAGE_BYTES+2)/3)*4||role<0||role>2||fit<0||fit>1||updated<0||revision==null)
                throw new IllegalArgumentException("Некорректная картинка карты");
            this.image=image;this.role=role;this.fit=fit;this.updated=updated;this.revision=revision;
            this.style=style==null?null:style.styleOnly();this.color=HexColor.normalize(color);
        }
    }
    public ImageVariant variant(int mode){return mode==2?gridImage:mode==1?compactImage:regularImage;}
    public ImageVariant imageForMode(int mode){ImageVariant v=variant(mode);return v==null?new ImageVariant(image,role,fit,0,""):v;}
    public CardAppearance forMode(int mode){
        ImageVariant v=variant(mode);if(v==null)return this;
        Builder b=new Builder(v.style==null?this:v.style);b.image=v.image;b.role=v.role;b.fit=v.fit;return b.build();
    }
    public String colorForMode(int mode,String fallback){ImageVariant v=variant(mode);return v==null||v.style==null?fallback:v.color;}
    public CardAppearance styleOnly(){
        Builder b=new Builder(this);b.image="";b.role=0;b.fit=0;b.regularImage=null;b.compactImage=null;b.gridImage=null;return b.build();
    }
    public boolean sameStyle(CardAppearance a){
        return textColor.equals(a.textColor)&&focusX==a.focusX&&focusY==a.focusY&&zoom==a.zoom&&opacity==a.opacity&&shade==a.shade
            &&fontSize==a.fontSize&&cornerRadius==a.cornerRadius&&alignment==a.alignment&&logoRight==a.logoRight
            &&showName==a.showName&&showNumber==a.showNumber&&showFormat==a.showFormat;
    }
    private static ImageVariant newest(ImageVariant a,ImageVariant b){
        if(a==null)return b;if(b==null)return a;
        int c=Long.compare(a.updated,b.updated);if(c==0)c=a.revision.compareTo(b.revision);return c>=0?a:b;
    }
    public static CardAppearance mergeImages(CardAppearance content,CardAppearance a,CardAppearance b){
        ImageVariant r=newest(a.regularImage,b.regularImage),c=newest(a.compactImage,b.compactImage),g=newest(a.gridImage,b.gridImage);
        if(content.regularImage==r&&content.compactImage==c&&content.gridImage==g)return content;
        Builder result=new Builder(content);result.regularImage=r;result.compactImage=c;result.gridImage=g;return result.build();
    }
    public static boolean imagesDiffer(CardAppearance a,CardAppearance b){
        for(int mode=0;mode<3;mode++){
            ImageVariant x=a.variant(mode),y=b.variant(mode);
            if(x==null&&y==null)continue;
            if(x==null||y==null||x.updated!=y.updated||!x.revision.equals(y.revision))return true;
        }return false;
    }
    private CardAppearance(Builder b){
        if(b.image==null||b.image.length()>((MAX_IMAGE_BYTES+2)/3)*4||b.role<0||b.role>2||b.fit<0||b.fit>1
                ||b.focusX<0||b.focusX>100||b.focusY<0||b.focusY>100||b.zoom<100||b.zoom>250
                ||b.opacity<0||b.opacity>100||b.shade<0||b.shade>85||(b.fontSize!=0&&b.fontSize<12)||b.fontSize>26
                ||(b.cornerRadius!=0&&b.cornerRadius<8)||b.cornerRadius>32||b.alignment<0||b.alignment>2)
            throw new IllegalArgumentException("Некорректное оформление карты");
        image=b.image;textColor=HexColor.normalize(b.textColor);role=b.role;fit=b.fit;focusX=b.focusX;focusY=b.focusY;
        zoom=b.zoom;opacity=b.opacity;shade=b.shade;fontSize=b.fontSize;cornerRadius=b.cornerRadius;
        alignment=b.alignment;logoRight=b.logoRight;showName=b.showName;showNumber=b.showNumber;showFormat=b.showFormat;
        regularImage=b.regularImage;compactImage=b.compactImage;gridImage=b.gridImage;
    }
    public static final class Builder {
        public String image="",textColor="";
        public ImageVariant regularImage,compactImage,gridImage;
        public void setVariant(int mode,ImageVariant value){if(mode==2)gridImage=value;else if(mode==1)compactImage=value;else regularImage=value;}
        public int role=0,fit=0,focusX=50,focusY=50,zoom=100,opacity=100,shade=50,fontSize=0,cornerRadius=0,alignment=0;
        public boolean logoRight=false,showName=true,showNumber=true,showFormat=true;
        public Builder(){}
        public Builder(CardAppearance a){
            image=a.image;textColor=a.textColor;role=a.role;fit=a.fit;focusX=a.focusX;focusY=a.focusY;zoom=a.zoom;
            opacity=a.opacity;shade=a.shade;fontSize=a.fontSize;cornerRadius=a.cornerRadius;alignment=a.alignment;
            logoRight=a.logoRight;showName=a.showName;showNumber=a.showNumber;showFormat=a.showFormat;
            regularImage=a.regularImage;compactImage=a.compactImage;gridImage=a.gridImage;
        }
        public CardAppearance build(){return new CardAppearance(this);}
    }
}
