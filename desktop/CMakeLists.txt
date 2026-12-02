cmake_minimum_required(VERSION 3.18)
project(treedaw_cli LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(CORE ${CMAKE_CURRENT_SOURCE_DIR}/../app/src/main/cpp)

add_library(treedaw STATIC
    ${CORE}/Engine.cpp
    ${CORE}/EngineAudio.cpp
    ${CORE}/EngineRender.cpp
    ${CORE}/treedaw_api.cpp
    ${CORE}/Arrangement.cpp
    ${CORE}/Sections.cpp
    ${CORE}/Demo.cpp)
target_include_directories(treedaw PUBLIC ${CORE})
target_compile_options(treedaw PRIVATE -O2 -Wall -Wextra -Wno-unused-parameter)

find_package(Threads REQUIRED)
target_link_libraries(treedaw PUBLIC Threads::Threads)
if(UNIX AND NOT APPLE)
    target_link_libraries(treedaw PUBLIC m)
endif()

add_executable(treedaw_cli cli.cpp)
target_link_libraries(treedaw_cli PRIVATE treedaw)
