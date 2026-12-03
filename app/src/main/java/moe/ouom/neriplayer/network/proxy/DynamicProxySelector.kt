package moe.ouom.neriplayer.network.proxy

/**
 * 上游可配置代理选择器；NovaBeat 不提供代理设置，固定为「未覆盖」。
 * 保留同名对象以让 WebViewNetworkRoute 原样编译。
 */
object DynamicProxySelector {
    @Volatile @JvmStatic var overrideProxy: Boolean = false
}
