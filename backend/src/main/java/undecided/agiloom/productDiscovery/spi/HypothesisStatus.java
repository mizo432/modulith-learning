package undecided.agiloom.productDiscovery.spi;

/** 仮説の状態（未検証／検証中／支持／反証）。 */
public enum HypothesisStatus {
  UNVERIFIED,
  VERIFYING,
  SUPPORTED,
  REFUTED
}
