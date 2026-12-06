# Builds libgosay.so: the say-it model's bridge, with llama.cpp linked in statically.
# Not part of the Gradle build; run tools/sayit/build-native.sh, which puts the result in jniLibs.
cmake_minimum_required(VERSION 3.22)
project(gosay C CXX)

set(CMAKE_CXX_STANDARD 17)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)

add_subdirectory(${LLAMA_DIR} llama)

add_library(gosay SHARED gosay.cpp)
target_link_libraries(gosay PRIVATE llama)
if(ANDROID)
  target_link_libraries(gosay PRIVATE log)
  target_link_options(gosay PRIVATE -Wl,--gc-sections -Wl,-z,max-page-size=16384 -Wl,--exclude-libs,ALL)
else()
  # A desktop build, only for tools/sayit/check-host.sh: the same bridge, driven from Java.
  find_package(JNI REQUIRED)
  target_include_directories(gosay PRIVATE ${JNI_INCLUDE_DIRS} ${HOST_STUBS})
endif()
