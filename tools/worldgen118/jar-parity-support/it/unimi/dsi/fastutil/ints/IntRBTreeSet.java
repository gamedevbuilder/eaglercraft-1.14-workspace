package it.unimi.dsi.fastutil.ints;
import java.util.Collection;
import java.util.TreeSet;
public final class IntRBTreeSet implements IntSortedSet {
 private final TreeSet<Integer> values = new TreeSet<Integer>();
 public IntRBTreeSet(Collection<? extends Integer> values) { this.values.addAll(values); }
 public boolean isEmpty() { return values.isEmpty(); }
 public int firstInt() { return values.first(); }
 public int lastInt() { return values.last(); }
 public IntBidirectionalIterator iterator() {
  final java.util.Iterator<Integer> it = values.iterator();
  return new IntBidirectionalIterator() { public boolean hasNext(){return it.hasNext();} public int nextInt(){return it.next();} };
 }
}
