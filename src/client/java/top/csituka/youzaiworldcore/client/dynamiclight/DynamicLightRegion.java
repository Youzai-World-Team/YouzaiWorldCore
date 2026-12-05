package top.csituka.youzaiworldcore.client.dynamiclight;

/** 区块编译区域持有创建时的光源快照，保证一次异步编译使用一致的数据。 */
public interface DynamicLightRegion {
    /** 此区域所属世界及其只读光场。 */
    DynamicLights.Snapshot youzaiworldcore$dynamicLightSnapshot();
}
