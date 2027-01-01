cmake_minimum_required(VERSION 3.22.1)
project("clash_jni")

add_library(clash_sub_core SHARED IMPORTED)
set_target_properties(clash_sub_core PROPERTIES
    IMPORTED_LOCATION "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libclash_sub_core.so"
)

add_library(clash_jni SHARED clash_jni.c)

find_library(log-lib log)

target_link_options(clash_jni PRIVATE "-Wl,-z,max-page-size=16384")

target_link_libraries(clash_jni
    clash_sub_core
    ${log-lib}
)
