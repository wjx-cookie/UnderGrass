package undergrass.mixin;

/** 让 mixin 能把自己的 Level 身份带出来，不依赖 LightEngine 私有字段名。 */
public interface LevelKeyDuck {
    String undergrass$levelKey();
}
