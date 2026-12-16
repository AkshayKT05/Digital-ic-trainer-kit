// =====================================================================
// union-find.js: port of UnionFind.java
//
// Java → JavaScript:
//   Java's HashMap<String, String> becomes a JavaScript Map. (A plain object {} would
//   also work, but a Map is the closer match: has() / get() / set() read like
//   containsKey() / get() / put().)
// =====================================================================

/**
 * Union-find (disjoint set) over terminal names. We use it to build nets: every wire
 * "unions" its two terminals, and afterwards two terminals are on the same net exactly
 * when find() returns the same representative. Uses path compression.
 */
export class UnionFind {
  /** @param {Iterable<string>} elements every terminal name */
  constructor(elements) {
    // parent.get(x) === x means x is the representative ("root") of its set.
    this.parent = new Map();
    for (const e of elements) {
      this.parent.set(e, e);
    }
  }

  contains(element) {
    return this.parent.has(element);
  }

  /** Returns the representative of the set that contains element. */
  find(element) {
    let root = element;
    while (this.parent.get(root) !== root) {
      root = this.parent.get(root);
    }
    // Path compression: point everything on the way directly at the root.
    let current = element;
    while (current !== root) {
      const next = this.parent.get(current);
      this.parent.set(current, root);
      current = next;
    }
    return root;
  }

  /** Merges the sets that contain a and b. */
  union(a, b) {
    const rootA = this.find(a);
    const rootB = this.find(b);
    if (rootA !== rootB) {
      this.parent.set(rootA, rootB);
    }
  }
}
