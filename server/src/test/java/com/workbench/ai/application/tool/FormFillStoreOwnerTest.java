package com.workbench.ai.application.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** session 归属回归：跨用户/单位/项目不能消费，正确归属只消费一次。 */
class FormFillStoreOwnerTest {

  private final FormFillStore store = new FormFillStore();

  @Test
  void onlyMatchingOwnerCanConsumeOnce() {
    FormFillOwner owner = new FormFillOwner("alice", 1L, 7L);
    store.put("owned", Map.of("name", "张三"), owner);

    assertNull(store.consume("owned", new FormFillOwner("bob", 1L, 7L)));
    assertEquals("张三", store.consume("owned", owner).get("name"));
    assertNull(store.consume("owned", owner), "正确归属也只能消费一次");
  }

  @Test
  void companyAndProjectArePartOfOwnership() {
    FormFillOwner owner = new FormFillOwner("alice", 1L, 7L);
    store.put("scope", Map.of("x", 1), owner);

    assertNull(store.consume("scope", new FormFillOwner("alice", 2L, 7L)));
    assertNull(store.consume("scope", new FormFillOwner("alice", 1L, 8L)));
    assertEquals(1, store.consume("scope", owner).get("x"));
  }

  @Test
  void ownerMatchRequiresIdentity() {
    FormFillOwner owner = new FormFillOwner("alice", 1L, 7L);
    assertTrue(owner.matches(new FormFillOwner("alice", 1L, 7L)));
    assertTrue(!owner.matches(new FormFillOwner("alice", 1L, 8L)));
  }
}
