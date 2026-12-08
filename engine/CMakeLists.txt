# TrophyNX engine for Android (and a desktop test build).
# The rules engine comes unchanged from the TrophyNX submodule; src/ holds the Android-side glue.
cmake_minimum_required(VERSION 3.18)
project(tnx_engine C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS ON)   # TrophyNX builds with gnu++17

set(TNX_UPSTREAM ${CMAKE_CURRENT_LIST_DIR}/../external/TrophyNX)
if(NOT EXISTS ${TNX_UPSTREAM}/source/rules.cpp)
    message(FATAL_ERROR "TrophyNX sources missing: run `git submodule update --init`")
endif()

add_library(tnx_engine STATIC
    ${TNX_UPSTREAM}/source/rules.cpp
    ${TNX_UPSTREAM}/source/memrules.cpp
    ${TNX_UPSTREAM}/source/fileutil.cpp
    ${TNX_UPSTREAM}/source/save_formats.cpp
    ${TNX_UPSTREAM}/source/json_doc.cpp
    ${TNX_UPSTREAM}/source/byml.cpp
    ${TNX_UPSTREAM}/source/cJSON.c
    src/dir_save_source.cpp
    src/tnx_engine.cpp
)
target_include_directories(tnx_engine PUBLIC ${TNX_UPSTREAM}/include src)
set_source_files_properties(${TNX_UPSTREAM}/source/cJSON.c PROPERTIES LANGUAGE C)
target_compile_options(tnx_engine PRIVATE $<$<COMPILE_LANGUAGE:CXX>:-fno-exceptions> -w)   # upstream code: theirs to warn about
set_target_properties(tnx_engine PROPERTIES POSITION_INDEPENDENT_CODE ON)

if(ANDROID)
    add_library(trophynx SHARED src/jni_bridge.cpp)
    target_link_libraries(trophynx tnx_engine log)
else()
    add_executable(tnx_cli cli/tnx_cli.cpp)
    target_link_libraries(tnx_cli tnx_engine)
    add_executable(test_folder_names test/test_folder_names.cpp)
    target_link_libraries(test_folder_names tnx_engine)
endif()
