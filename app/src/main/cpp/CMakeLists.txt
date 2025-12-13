cmake_minimum_required(VERSION 3.22.1)
project("xiaozhi_audio")

find_package(oboe REQUIRED CONFIG)

add_library(xiaozhi_audio SHARED
    oboe_player.cpp
)

target_link_libraries(xiaozhi_audio
    oboe::oboe
    android
    log
)
