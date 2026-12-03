package moe.ouom.neriplayer.network.proxy

/** 上游可配置 DoH；NovaBeat 使用系统 DNS，固定 false。 */
object NetworkDns {
    @Volatile @JvmStatic var usesDnsOverHttps: Boolean = false
}
