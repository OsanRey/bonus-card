package ru.bonuscard.wallet;

import java.util.Locale;

public final class HexColor {
    public static String normalize(String value){
        String hex=value.trim().toUpperCase(Locale.ROOT);
        if(hex.isEmpty())return "";
        if(hex.startsWith("#"))hex=hex.substring(1);
        if(hex.matches("[0-9A-F]{3}"))hex=""+hex.charAt(0)+hex.charAt(0)+hex.charAt(1)+hex.charAt(1)+hex.charAt(2)+hex.charAt(2);
        if(!hex.matches("[0-9A-F]{6}"))throw new IllegalArgumentException("Введите HEX-цвет, например #315B49");
        return "#"+hex;
    }
    public static int parse(String value){
        String hex=normalize(value);if(hex.isEmpty())throw new IllegalArgumentException("Цвет не указан");
        return 0xff000000|(int)Long.parseLong(hex.substring(1),16);
    }
    public static String format(int color){return String.format(Locale.ROOT,"#%06X",color&0xffffff);}
    private static double linear(int channel){double value=channel/255.0;return value<=0.04045?value/12.92:Math.pow((value+0.055)/1.055,2.4);}
    public static int foreground(int background){
        double luminance=.2126*linear((background>>16)&255)+.7152*linear((background>>8)&255)+.0722*linear(background&255);
        return (luminance+.05)/.05>=1.05/(luminance+.05)?0xff000000:0xffffffff;
    }
}
