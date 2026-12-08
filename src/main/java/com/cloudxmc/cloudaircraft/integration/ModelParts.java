package com.cloudxmc.cloudaircraft.integration;

import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.util.function.BonePredicate;

/** BM 3.5.1 的空分组没有 display，按祖先名匹配实际渲染骨骼。 */
public final class ModelParts {
  private ModelParts() {}

  public static BonePredicate subtree(String name) {
    return BonePredicate.of(BonePredicate.State.NOT_SET, bone -> {
      for (RenderedBone current = bone; current != null; current = current.getParent())
        if (current.name().name().equalsIgnoreCase(name)) return true;
      return false;
    });
  }
}
