package moe.ouom.neriplayer.network.proxy

import java.net.Proxy

/**
 * 上游可配置代理选择器；NovaBeat 不提供代理设置，固定为「无覆盖」。
 * 保留同名对象与字段类型（Proxy?）以让 WebViewNetworkRoute 原样编译。
 */
object DynamicProxySelector {
    @Volatile @JvmStatic var overrideProxy: Proxy? = null
}
