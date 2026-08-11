package fr.an.spark.gateway.utils;

public class ObjUtils {

    public static <T extends Comparable<T>> int compareNullable(T a, T b) {
        if (a == null) {
            return (b == null) ? 0 : -1;
        } else if (b == null) {
            return 1;
        }
        return a.compareTo(b);
    }


}
