package local.calmpad;
interface IBridge {
 void destroy() = 16777114;
 String call(int action, String pkg, int uid) = 1;
}
