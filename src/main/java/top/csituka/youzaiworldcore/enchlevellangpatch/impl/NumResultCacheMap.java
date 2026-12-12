package top.csituka.youzaiworldcore.enchlevellangpatch.impl;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;

import java.util.function.IntFunction;

final class NumResultCacheMap extends Int2ObjectLinkedOpenHashMap<String> {
    @java.io.Serial
    private static final long serialVersionUID = 1L;
    private static final int CAPACITY = 32767;

    NumResultCacheMap() {
        super(1024);
    }

    private void checkOutOfBounds() {
        if (CAPACITY <= size)
            removeFirst();
    }

    @Override
    public String computeIfAbsent(int k, IntFunction<? extends String> mappingFunction) {
        String t = super.computeIfAbsent(k, mappingFunction);
        checkOutOfBounds();
        return t;
    }
}
