package undecided.authorization.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/**
 * JSON 応答を値単位で検査するためのテスト補助。
 *
 * <p>秘匿項目が出ていないことを、本文の文字列一致ではなく、全階層のプロパティ名と値を取り出して確かめるために使う。
 */
public final class JsonTestSupport {

  private JsonTestSupport() {}

  /** 全階層（配列の要素を含む）のプロパティ名を返す。 */
  public static List<String> allPropertyNames(JsonNode node) {
    List<String> names = new ArrayList<>();
    collectPropertyNames(node, names);
    return names;
  }

  /** 全階層（配列の要素を含む）のスカラー値を文字列で返す。 */
  public static List<String> allScalarValues(JsonNode node) {
    List<String> values = new ArrayList<>();
    collectScalarValues(node, values);
    return values;
  }

  private static void collectPropertyNames(JsonNode node, List<String> names) {
    if (node.isObject()) {
      for (Map.Entry<String, JsonNode> property : node.properties()) {
        names.add(property.getKey());
        collectPropertyNames(property.getValue(), names);
      }
    } else if (node.isArray()) {
      for (JsonNode element : node) {
        collectPropertyNames(element, names);
      }
    }
  }

  private static void collectScalarValues(JsonNode node, List<String> values) {
    if (node.isObject()) {
      for (Map.Entry<String, JsonNode> property : node.properties()) {
        collectScalarValues(property.getValue(), values);
      }
    } else if (node.isArray()) {
      for (JsonNode element : node) {
        collectScalarValues(element, values);
      }
    } else if (node.isValueNode() && !node.isNull()) {
      values.add(node.asString());
    }
  }
}
