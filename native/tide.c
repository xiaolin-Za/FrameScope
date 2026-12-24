#include <jni.h>
#include <vulkan/vulkan.h>
#include <math.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <android/log.h>
typedef struct {VkBuffer b; VkDeviceMemory m; void* p; VkDeviceAddress a;} Buf;
typedef struct {
 VkInstance inst; VkPhysicalDevice gpu; VkDevice dev; VkQueue q; uint32_t family;
 VkCommandPool pool; VkCommandBuffer cmd; VkFence fence;
 PFN_vkCreateAccelerationStructureKHR createAS;
 PFN_vkDestroyAccelerationStructureKHR destroyAS;
 PFN_vkGetAccelerationStructureBuildSizesKHR sizes;
 PFN_vkGetAccelerationStructureDeviceAddressKHR address;
 PFN_vkCmdBuildAccelerationStructuresKHR build;
 VkAccelerationStructureKHR bottom,top;
 Buf vertices,instance,blas,tlas,tmp,pixels;
 VkDescriptorSetLayout layout; VkPipelineLayout pl; VkPipeline pipeline;
 VkDescriptorPool descriptors; VkDescriptorSet set;
 int tris;
} State;
#define CHECK(call) do{VkResult r=(call);if(r!=VK_SUCCESS){__android_log_print(6,"TideVK","line %d result %d",__LINE__,r);return 0;}}while(0)
#define JNI(fun) Java_local_calmpad_TideVK_##fun
static int buffer(State*s,Buf* b,VkDeviceSize bytes,VkBufferUsageFlags usage,int host){
 VkBufferCreateInfo ci={.sType=VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO,.size=bytes,.usage=usage|VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT};
 CHECK(vkCreateBuffer(s->dev,&ci,0,&b->b));
 VkMemoryRequirements req;vkGetBufferMemoryRequirements(s->dev,b->b,&req);
 VkPhysicalDeviceMemoryProperties prop;vkGetPhysicalDeviceMemoryProperties(s->gpu,&prop);
 uint32_t flags=host?(VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT):VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT;
 uint32_t i=0;
 for(;i<prop.memoryTypeCount;i++)if((req.memoryTypeBits&(1u<<i))&&(prop.memoryTypes[i].propertyFlags&flags)==flags)break;
 if(i>=prop.memoryTypeCount)return 0;
 VkMemoryAllocateFlagsInfo af={.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_FLAGS_INFO,.flags=VK_MEMORY_ALLOCATE_DEVICE_ADDRESS_BIT};
 VkMemoryAllocateInfo mi={.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO,.pNext=&af,.allocationSize=req.size,.memoryTypeIndex=i};
 CHECK(vkAllocateMemory(s->dev,&mi,0,&b->m));CHECK(vkBindBufferMemory(s->dev,b->b,b->m,0));
 if(host){CHECK(vkMapMemory(s->dev,b->m,0,bytes,0,&b->p));}
 VkBufferDeviceAddressInfo ai={.sType=VK_STRUCTURE_TYPE_BUFFER_DEVICE_ADDRESS_INFO,.buffer=b->b};
 PFN_vkGetBufferDeviceAddress addr=(PFN_vkGetBufferDeviceAddress)vkGetDeviceProcAddr(s->dev,"vkGetBufferDeviceAddress");if(!addr)return 0;b->a=addr(s->dev,&ai);return b->a!=0;
}
static void drop(State*s,Buf*b){
 if(b->p)vkUnmapMemory(s->dev,b->m);if(b->b)vkDestroyBuffer(s->dev,b->b,0);if(b->m)vkFreeMemory(s->dev,b->m,0);memset(b,0,sizeof(*b));
}
static void shutdownRT(State*s){
 if(!s)return;
 if(s->dev){
  vkDeviceWaitIdle(s->dev);
  vkDestroyPipeline(s->dev,s->pipeline,0);vkDestroyPipelineLayout(s->dev,s->pl,0);
  vkDestroyDescriptorPool(s->dev,s->descriptors,0);vkDestroyDescriptorSetLayout(s->dev,s->layout,0);
  if(s->top)s->destroyAS(s->dev,s->top,0);if(s->bottom)s->destroyAS(s->dev,s->bottom,0);
  drop(s,&s->pixels);drop(s,&s->tmp);drop(s,&s->blas);drop(s,&s->tlas);drop(s,&s->vertices);drop(s,&s->instance);
  vkDestroyFence(s->dev,s->fence,0);vkDestroyCommandPool(s->dev,s->pool,0);vkDestroyDevice(s->dev,0);
 }
 if(s->inst)vkDestroyInstance(s->inst,0);free(s);
}
static int setup(State*s){
 VkApplicationInfo app={.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO,.pApplicationName="Tidal Array",.apiVersion=VK_API_VERSION_1_2};
 VkInstanceCreateInfo ci={.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO,.pApplicationInfo=&app};
 CHECK(vkCreateInstance(&ci,0,&s->inst));
 uint32_t n=1;VkResult result=vkEnumeratePhysicalDevices(s->inst,&n,&s->gpu);if(!n||result<0)return 0;
 VkPhysicalDeviceProperties props;vkGetPhysicalDeviceProperties(s->gpu,&props);if(props.apiVersion<VK_API_VERSION_1_2)return 0;
 VkQueueFamilyProperties families[32];n=32;vkGetPhysicalDeviceQueueFamilyProperties(s->gpu,&n,families);
 for(;s->family<n;s->family++)if(families[s->family].queueFlags&VK_QUEUE_COMPUTE_BIT)break;if(s->family==n)return 0;
 float one=1;
 VkDeviceQueueCreateInfo qi={.sType=VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO,.queueFamilyIndex=s->family,.queueCount=1,.pQueuePriorities=&one};
 VkPhysicalDeviceRayQueryFeaturesKHR rq={.sType=VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_RAY_QUERY_FEATURES_KHR,.rayQuery=VK_TRUE};
 VkPhysicalDeviceAccelerationStructureFeaturesKHR ac={.sType=VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_ACCELERATION_STRUCTURE_FEATURES_KHR,.pNext=&rq,.accelerationStructure=VK_TRUE};
 VkPhysicalDeviceBufferDeviceAddressFeatures ba={.sType=VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_BUFFER_DEVICE_ADDRESS_FEATURES,.pNext=&ac,.bufferDeviceAddress=VK_TRUE};
 const char* ext[]={"VK_KHR_acceleration_structure","VK_KHR_ray_query","VK_KHR_deferred_host_operations"};
 VkDeviceCreateInfo di={.sType=VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO,.queueCreateInfoCount=1,.pQueueCreateInfos=&qi,.enabledExtensionCount=3,.ppEnabledExtensionNames=ext,.pNext=&ba};
 CHECK(vkCreateDevice(s->gpu,&di,0,&s->dev));vkGetDeviceQueue(s->dev,s->family,0,&s->q);
 #define LOAD(field,fn) s->field=(PFN_##fn)vkGetDeviceProcAddr(s->dev,#fn);if(!s->field)return 0
 LOAD(createAS,vkCreateAccelerationStructureKHR);LOAD(destroyAS,vkDestroyAccelerationStructureKHR);
 LOAD(build,vkCmdBuildAccelerationStructuresKHR);LOAD(sizes,vkGetAccelerationStructureBuildSizesKHR);
 LOAD(address,vkGetAccelerationStructureDeviceAddressKHR);
 VkCommandPoolCreateInfo pool={.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO,.flags=VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT,.queueFamilyIndex=s->family};
 CHECK(vkCreateCommandPool(s->dev,&pool,0,&s->pool));
 VkCommandBufferAllocateInfo ai={.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO,.commandPool=s->pool,.commandBufferCount=1};
 CHECK(vkAllocateCommandBuffers(s->dev,&ai,&s->cmd));
 VkFenceCreateInfo f={.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};CHECK(vkCreateFence(s->dev,&f,0,&s->fence));return 1;
}
static int begin(State*s){
 CHECK(vkResetCommandBuffer(s->cmd,0));
 VkCommandBufferBeginInfo bi={.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO,.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT};
 CHECK(vkBeginCommandBuffer(s->cmd,&bi));return 1;
}
static int submit(State*s){
 CHECK(vkEndCommandBuffer(s->cmd));CHECK(vkResetFences(s->dev,1,&s->fence));
 VkSubmitInfo sub={.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO,.commandBufferCount=1,.pCommandBuffers=&s->cmd};
 CHECK(vkQueueSubmit(s->q,1,&sub,s->fence));CHECK(vkWaitForFences(s->dev,1,&s->fence,1,10000000000ULL));return 1;
}
static int accel(State*s,int top){
 VkAccelerationStructureGeometryKHR geo={.sType=VK_STRUCTURE_TYPE_ACCELERATION_STRUCTURE_GEOMETRY_KHR,.geometryType=top?VK_GEOMETRY_TYPE_INSTANCES_KHR:VK_GEOMETRY_TYPE_TRIANGLES_KHR,.flags=VK_GEOMETRY_OPAQUE_BIT_KHR};
 uint32_t count=top?1:s->tris;
 if(top){
  VkAccelerationStructureDeviceAddressInfoKHR a={.sType=VK_STRUCTURE_TYPE_ACCELERATION_STRUCTURE_DEVICE_ADDRESS_INFO_KHR,.accelerationStructure=s->bottom};
  VkAccelerationStructureInstanceKHR ins={.instanceCustomIndex=0,.mask=255,.flags=VK_GEOMETRY_INSTANCE_TRIANGLE_FACING_CULL_DISABLE_BIT_KHR,.accelerationStructureReference=s->address(s->dev,&a)};
  for(int i=0;i<3;i++)ins.transform.matrix[i][i]=1;
  if(!buffer(s,&s->instance,sizeof(ins),VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR,1))return 0;
  memcpy(s->instance.p,&ins,sizeof(ins));
  geo.geometry.instances=(VkAccelerationStructureGeometryInstancesDataKHR){.sType=VK_STRUCTURE_TYPE_ACCELERATION_STRUCTURE_GEOMETRY_INSTANCES_DATA_KHR,.data.deviceAddress=s->instance.a};
 }else geo.geometry.triangles=(VkAccelerationStructureGeometryTrianglesDataKHR){.sType=VK_STRUCTURE_TYPE_ACCELERATION_STRUCTURE_GEOMETRY_TRIANGLES_DATA_KHR,.vertexFormat=VK_FORMAT_R32G32B32_SFLOAT,.vertexData.deviceAddress=s->vertices.a,.vertexStride=16,.maxVertex=count*3-1,.indexType=VK_INDEX_TYPE_NONE_KHR};
 VkAccelerationStructureBuildGeometryInfoKHR info={.sType=VK_STRUCTURE_TYPE_ACCELERATION_STRUCTURE_BUILD_GEOMETRY_INFO_KHR,.type=top?VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR:VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR,.flags=VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR,.geometryCount=1,.pGeometries=&geo};
 VkAccelerationStructureBuildSizesInfoKHR sz={.sType=VK_STRUCTURE_TYPE_ACCELERATION_STRUCTURE_BUILD_SIZES_INFO_KHR};
 s->sizes(s->dev,VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR,&info,&count,&sz);
 Buf* buf=top?&s->tlas:&s->blas;
 if(!buffer(s,buf,sz.accelerationStructureSize,VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR,0)||!buffer(s,&s->tmp,sz.buildScratchSize+4096,VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,0))return 0;
 VkAccelerationStructureCreateInfoKHR as={.sType=VK_STRUCTURE_TYPE_ACCELERATION_STRUCTURE_CREATE_INFO_KHR,.buffer=buf->b,.size=sz.accelerationStructureSize,.type=info.type};
 VkAccelerationStructureKHR* obj=top?&s->top:&s->bottom;
 CHECK(s->createAS(s->dev,&as,0,obj));info.dstAccelerationStructure=*obj;info.scratchData.deviceAddress=(s->tmp.a+4095)&~4095ULL;
 VkAccelerationStructureBuildRangeInfoKHR range={.primitiveCount=count};const VkAccelerationStructureBuildRangeInfoKHR* ranges=&range;
 if(!begin(s))return 0;
 s->build(s->cmd,1,&info,&ranges);
 VkMemoryBarrier mb={.sType=VK_STRUCTURE_TYPE_MEMORY_BARRIER,.srcAccessMask=VK_ACCESS_ACCELERATION_STRUCTURE_WRITE_BIT_KHR,.dstAccessMask=VK_ACCESS_ACCELERATION_STRUCTURE_READ_BIT_KHR};
 vkCmdPipelineBarrier(s->cmd,VK_PIPELINE_STAGE_ACCELERATION_STRUCTURE_BUILD_BIT_KHR,VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,0,1,&mb,0,0,0,0);
 if(!submit(s))return 0;drop(s,&s->tmp);return 1;
}

static int pipeline(State*s,const void* code,int bytes){
 if(!buffer(s,&s->pixels,3840u*2160u*4u,VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,1))return 0;
 VkDescriptorSetLayoutBinding binding[3];
 for(int j=0;j<3;j++)binding[j]=(VkDescriptorSetLayoutBinding){.binding=j,.descriptorType=j?VK_DESCRIPTOR_TYPE_STORAGE_BUFFER:VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR,.descriptorCount=1,.stageFlags=VK_SHADER_STAGE_COMPUTE_BIT};
 VkDescriptorSetLayoutCreateInfo li={.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO,.bindingCount=3,.pBindings=binding};
 CHECK(vkCreateDescriptorSetLayout(s->dev,&li,0,&s->layout));
 VkPushConstantRange range={VK_SHADER_STAGE_COMPUTE_BIT,0,20};
 VkPipelineLayoutCreateInfo pi={.sType=VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO,.setLayoutCount=1,.pSetLayouts=&s->layout,.pushConstantRangeCount=1,.pPushConstantRanges=&range};
 CHECK(vkCreatePipelineLayout(s->dev,&pi,0,&s->pl));
 VkShaderModuleCreateInfo sm={.sType=VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO,.codeSize=bytes,.pCode=code};
 VkShaderModule module;CHECK(vkCreateShaderModule(s->dev,&sm,0,&module));
 VkComputePipelineCreateInfo cp={.sType=VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO,.layout=s->pl,.stage={.sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO,.stage=VK_SHADER_STAGE_COMPUTE_BIT,.module=module,.pName="main"}};
 VkResult result=vkCreateComputePipelines(s->dev,VK_NULL_HANDLE,1,&cp,0,&s->pipeline);vkDestroyShaderModule(s->dev,module,0);CHECK(result);
 VkDescriptorPoolSize sizes[2]={{VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR,1},{VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,2}};
 VkDescriptorPoolCreateInfo dpi={.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO,.maxSets=1,.poolSizeCount=2,.pPoolSizes=sizes};
 CHECK(vkCreateDescriptorPool(s->dev,&dpi,0,&s->descriptors));
 VkDescriptorSetAllocateInfo dai={.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO,.descriptorPool=s->descriptors,.descriptorSetCount=1,.pSetLayouts=&s->layout};
 CHECK(vkAllocateDescriptorSets(s->dev,&dai,&s->set));
 VkWriteDescriptorSetAccelerationStructureKHR top={.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET_ACCELERATION_STRUCTURE_KHR,.accelerationStructureCount=1,.pAccelerationStructures=&s->top};
 VkDescriptorBufferInfo desc[2]={{s->vertices.b,0,VK_WHOLE_SIZE},{s->pixels.b,0,VK_WHOLE_SIZE}};
 VkWriteDescriptorSet write[3];for(int j=0;j<3;j++)write[j]=(VkWriteDescriptorSet){.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET,.pNext=j?NULL:&top,.dstSet=s->set,.dstBinding=j,.descriptorCount=1,.descriptorType=binding[j].descriptorType,.pBufferInfo=j?desc+j-1:NULL};
 vkUpdateDescriptorSets(s->dev,3,write,0,NULL);return 1;
}
JNIEXPORT jlong JNICALL JNI(open)(JNIEnv*e,jclass cls,jobject points,jint n,jbyteArray shader){
 State*s=calloc(1,sizeof(State));if(!s)return 0;
 s->tris=n/48;
 if(n<48||n%48||(*e)->GetDirectBufferCapacity(e,points)<n||!setup(s)||!buffer(s,&s->vertices,n,VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR|VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,1))goto fail;
 memcpy(s->vertices.p,(*e)->GetDirectBufferAddress(e,points),n);
 if(!accel(s,0)||!accel(s,1))goto fail;
 jbyte* code=(*e)->GetByteArrayElements(e,shader,NULL);if(!code)goto fail;
 int ok=pipeline(s,code,(*e)->GetArrayLength(e,shader));(*e)->ReleaseByteArrayElements(e,shader,code,JNI_ABORT);
 if(ok)return (jlong)(uintptr_t)s;
 fail:shutdownRT(s);return 0;
}
JNIEXPORT jobject JNICALL JNI(pixels)(JNIEnv*e,jclass cls,jlong ptr){
 State*s=(State*)(uintptr_t)ptr;return (*e)->NewDirectByteBuffer(e,s->pixels.p,3840*2160*4);
}
JNIEXPORT jboolean JNICALL JNI(draw)(JNIEnv*e,jclass cls,jlong ptr,jint w,jint h,jfloat phase,jfloat time,jint quality){
 State*s=(State*)(uintptr_t)ptr;if(w<=0||w>3840||h<=0||h>2160||!begin(s))return 0;
 struct {int w,h;float phase,time;int quality;} pc={w,h,phase,time,quality};
 vkCmdBindPipeline(s->cmd,VK_PIPELINE_BIND_POINT_COMPUTE,s->pipeline);
 vkCmdBindDescriptorSets(s->cmd,VK_PIPELINE_BIND_POINT_COMPUTE,s->pl,0,1,&s->set,0,NULL);
 vkCmdPushConstants(s->cmd,s->pl,VK_SHADER_STAGE_COMPUTE_BIT,0,sizeof(pc),&pc);
 vkCmdDispatch(s->cmd,(w+7)/8,(h+7)/8,1);
 VkMemoryBarrier mb={.sType=VK_STRUCTURE_TYPE_MEMORY_BARRIER,.srcAccessMask=VK_ACCESS_SHADER_WRITE_BIT,.dstAccessMask=VK_ACCESS_HOST_READ_BIT};
 vkCmdPipelineBarrier(s->cmd,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,VK_PIPELINE_STAGE_HOST_BIT,0,1,&mb,0,NULL,0,NULL);return submit(s);
}
JNIEXPORT void JNICALL JNI(close)(JNIEnv*e,jclass cls,jlong ptr){shutdownRT((State*)(uintptr_t)ptr);}
