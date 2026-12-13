package undergrass.pollen.client;

import net.minecraft.client.model.AllayModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import undergrass.entity.PollenSprite;

/**
 * 花粉精灵模型：暂时借用悦灵的外形，**几何直接取原版悦灵的 LayerDefinition**
 * 注册到我们自己的模型层，贴图整份复制成 undergrass 自己的资源，
 * 不引用 minecraft:allay 的模型层或贴图路径。日后换正式模型只改这个类。
 *
 * 这里没有重写任何 CubeListBuilder 常量：悦灵模型的 UV / 部件 / pose 全部
 * 由 AllayModel.createBodyLayer() 原样提供，避免手写几何走样。
 */
public final class PollenSpriteModel extends HierarchicalModel<PollenSprite> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("undergrass", "pollen_sprite"), "main");

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightWing;
    private final ModelPart leftWing;

    /** 烘焙出来的是悦灵那一套部件名，按名字取；名字意外变化时退化为整体，不崩。 */
    public PollenSpriteModel(ModelPart baked) {
        this.root = baked;
        ModelPart body = part(baked, "body");
        this.head = part(body, "head");
        this.rightWing = part(body, "right_wing");
        this.leftWing = part(body, "left_wing");
    }

    private static ModelPart part(ModelPart from, String name) {
        try {
            return from.getChild(name);
        } catch (RuntimeException ignored) {
            return from;
        }
    }

    /** 复制（而非引用）悦灵几何：注册到 undergrass:pollen_sprite 模型层。 */
    public static LayerDefinition createBodyLayer() {
        return AllayModel.createBodyLayer();
    }

    @Override
    public ModelPart root() {
        return root;
    }

    /** 动画按悦灵的要点：头随视线、翅膀按飞行节奏摆。 */
    @Override
    public void setupAnim(PollenSprite entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        head.xRot = headPitch * 0.017453292F;
        head.yRot = netHeadYaw * 0.017453292F;
        float flap = Mth.cos(ageInTicks * 0.6F) * 0.45F;
        rightWing.zRot = -flap;
        leftWing.zRot = flap;
    }
}
