package ru.bonuscard.wallet;

import android.content.ContentResolver;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;
import android.util.LruCache;
import java.io.*;

final class ArtworkImages {
    private static final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(12*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    static Bitmap decode(String encoded){
        if(encoded.isEmpty())return null;Bitmap cached=cache.get(encoded);if(cached!=null)return cached;
        try{
            byte[] bytes=Base64.decode(encoded,Base64.NO_WRAP);if(bytes.length>CardAppearance.MAX_IMAGE_BYTES)return null;
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
            if(bounds.outWidth<=0||bounds.outHeight<=0||(long)bounds.outWidth*bounds.outHeight>8_000_000)return null;
            bounds.inJustDecodeBounds=false;bounds.inSampleSize=1;
            while(Math.max(bounds.outWidth,bounds.outHeight)/bounds.inSampleSize>768)bounds.inSampleSize*=2;
            Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);if(bitmap!=null)cache.put(encoded,bitmap);return bitmap;
        }catch(IllegalArgumentException e){return null;}
    }
    static final class CropSource {
        final Uri uri;final Bitmap preview;final int width,height,rawWidth,rawHeight,orientation;
        CropSource(Uri uri,Bitmap preview,int width,int height,int rawWidth,int rawHeight,int orientation){
            this.uri=uri;this.preview=preview;this.width=width;this.height=height;this.rawWidth=rawWidth;this.rawHeight=rawHeight;this.orientation=orientation;
        }
    }
    static final class CropSizeException extends IOException{
        CropSizeException(){super("Фрагмент слишком большой. Увеличьте масштаб картинки, чтобы выбрать меньшую часть. Качество и пропорции сохранятся.");}
    }
    static CropSource preview(ContentResolver resolver,Uri uri)throws IOException{
        Bitmap bitmap;
        int[] original=new int[2];int orientation=1;
        if(Build.VERSION.SDK_INT>=28){
            bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri),(decoder,info,source)->{
                original[0]=info.getSize().getWidth();original[1]=info.getSize().getHeight();
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);float factor=Math.min(1f,1600f/Math.max(original[0],original[1]));
                decoder.setTargetSize(Math.max(1,Math.round(info.getSize().getWidth()*factor)),Math.max(1,Math.round(info.getSize().getHeight()*factor)));
            });
        }else{
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            try(InputStream input=resolver.openInputStream(uri)){BitmapFactory.decodeStream(input,null,options);}
            if(options.outWidth<=0||options.outHeight<=0)throw new IOException("Не удалось открыть изображение");
            original[0]=options.outWidth;original[1]=options.outHeight;
            options.inJustDecodeBounds=false;options.inSampleSize=1;
            while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1600)options.inSampleSize*=2;
            try(InputStream input=resolver.openInputStream(uri)){bitmap=BitmapFactory.decodeStream(input,null,options);}
            if(bitmap!=null){
                try(InputStream input=resolver.openInputStream(uri)){
                    android.media.ExifInterface exif=new android.media.ExifInterface(input);orientation=exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);Matrix matrix=orientationMatrix(orientation);
                    if(!matrix.isIdentity()){Bitmap rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),matrix,true);if(rotated!=bitmap)bitmap.recycle();bitmap=rotated;}
                }catch(IOException ignored){}
            }
        }
        if(bitmap==null)throw new IOException("Не удалось открыть изображение");
        int width=orientation>=5&&orientation<=8?original[1]:original[0],height=orientation>=5&&orientation<=8?original[0]:original[1];
        return new CropSource(uri,bitmap,width,height,original[0],original[1],orientation);
    }
    private static Matrix orientationMatrix(int orientation){
        Matrix matrix=new Matrix();
        if(orientation==3)matrix.postRotate(180);else if(orientation==6)matrix.postRotate(90);else if(orientation==8)matrix.postRotate(270);
        else if(orientation==2)matrix.setScale(-1,1);else if(orientation==4)matrix.setScale(1,-1);
        else if(orientation==5){matrix.setScale(-1,1);matrix.postRotate(270);}else if(orientation==7){matrix.setScale(-1,1);matrix.postRotate(90);}
        return matrix;
    }
    static String crop(ContentResolver resolver,CropSource source,Rect selected)throws IOException{
        return crop(resolver,source,selected,0);
    }
    static String crop(ContentResolver resolver,CropSource source,Rect selected,float cornerFraction)throws IOException{
        Rect region=new Rect(selected);
        if(!region.intersect(0,0,source.width,source.height)||region.width()<1||region.height()<1)throw new IOException("Выберите фрагмент картинки");
        if((long)region.width()*region.height()>8_000_000)throw new CropSizeException();
        Bitmap bitmap;
        if(Build.VERSION.SDK_INT>=28){
            bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,source.uri),(decoder,info,input)->{
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setCrop(region);
            });
        }else{
            Matrix transform=orientationMatrix(source.orientation);RectF full=new RectF(0,0,source.rawWidth,source.rawHeight);transform.mapRect(full);transform.postTranslate(-full.left,-full.top);
            Matrix inverse=new Matrix();transform.invert(inverse);RectF mapped=new RectF(region);inverse.mapRect(mapped);Rect raw=new Rect();mapped.roundOut(raw);raw.intersect(0,0,source.rawWidth,source.rawHeight);
            try(InputStream input=resolver.openInputStream(source.uri)){
                BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(input,false);
                try{bitmap=decoder.decodeRegion(raw,new BitmapFactory.Options());}finally{decoder.recycle();}
            }
            Matrix rotation=orientationMatrix(source.orientation);
            if(bitmap!=null&&!rotation.isIdentity()){
                Bitmap rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),rotation,true);if(rotated!=bitmap)bitmap.recycle();bitmap=rotated;
            }
        }
        if(bitmap==null)throw new IOException("Не удалось прочитать фрагмент");
        try{
            if(cornerFraction>0){
                Bitmap rounded=Bitmap.createBitmap(bitmap.getWidth(),bitmap.getHeight(),Bitmap.Config.ARGB_8888);
                Paint mask=new Paint(Paint.ANTI_ALIAS_FLAG);mask.setFilterBitmap(false);mask.setShader(new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP));
                float radius=bitmap.getHeight()*Math.min(.5f,cornerFraction);
                new Canvas(rounded).drawRoundRect(0,0,bitmap.getWidth(),bitmap.getHeight(),radius,radius,mask);
                bitmap.recycle();bitmap=rounded;
            }
            ByteArrayOutputStream output=new ByteArrayOutputStream();
            if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))throw new IOException("Не удалось сохранить фрагмент");
            if(output.size()>CardAppearance.MAX_IMAGE_BYTES)throw new CropSizeException();
            return Base64.encodeToString(output.toByteArray(),Base64.NO_WRAP);
        }finally{bitmap.recycle();}
    }
}
