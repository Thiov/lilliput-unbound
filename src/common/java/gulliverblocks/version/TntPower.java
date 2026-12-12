//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ /**
//$$  * A primed TNT's explosion power before 1.21.2, which has none of its own (always 4): MixinPrimedTntPowerClassic
//$$  * gives each one, saved as the newer versions save it, so an exported 1/8 TNT keeps its world power (P5). The remap
//$$  * points the newer accessor (mixin/PrimedTntAccessor) here.
//$$  */
//$$ public interface TntPower {
//$$     float gb$power();
//$$
//$$     void gb$setPower(float power);
//$$ }
//#endif
