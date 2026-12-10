package com.akshay.trainerkit.engine;

import java.util.HashMap;
import java.util.Map;

/**
 * Union-find (disjoint set) over terminal names. We use it to build nets:
 * every wire "unions" its two terminals, and afterwards two terminals are on the
 * same net exactly when {@link #find(String)} returns the same representative.
 *
 * <p>Uses path compression to keep {@code find} fast. For ~100 terminals speed
 * hardly matters, but it is the standard way to write it.
 */
public class UnionFind {

    // parent.get(x) == x means x is the representative ("root") of its set.
    private final Map<String, String> parent = new HashMap<>();

    public UnionFind(Iterable<String> elements) {
        for (String e : elements) {
            parent.put(e, e);
        }
    }

    public boolean contains(String element) {
        return parent.containsKey(element);
    }

    /** Returns the representative of the set that contains {@code element}. */
    public String find(String element) {
        String root = element;
        while (!parent.get(root).equals(root)) {
            root = parent.get(root);
        }
        // Path compression: point everything on the way directly at the root.
        String current = element;
        while (!current.equals(root)) {
            String next = parent.get(current);
            parent.put(current, root);
            current = next;
        }
        return root;
    }

    /** Merges the sets that contain {@code a} and {@code b}. */
    public void union(String a, String b) {
        String rootA = find(a);
        String rootB = find(b);
        if (!rootA.equals(rootB)) {
            parent.put(rootA, rootB);
        }
    }
}
