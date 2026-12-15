cmake_minimum_required(VERSION 3.22.1)
project(offline_translator)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(THIRD_PARTY_DIR ${CMAKE_CURRENT_SOURCE_DIR}/third_party)

option(OT_WITH_SENTENCEPIECE "Build SentencePiece" ON)
option(OT_WITH_WHISPER "Build whisper.cpp" ON)
option(OT_WITH_SHERPA_TTS "Build sherpa-onnx TTS" OFF)
option(OT_WITH_TESSERACT "Build Tesseract OCR" OFF)

add_library(offline_translator SHARED
    jni_common.cpp
    sentencepiece_jni.cpp
    whisper_jni.cpp
    sherpa_tts_jni.cpp
    tesseract_jni.cpp
    pack_crypto_jni.cpp
)

target_include_directories(offline_translator PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

find_library(log-lib log)
find_library(android-lib android)
target_link_libraries(offline_translator ${log-lib} ${android-lib})

# ---- SentencePiece ----
if(OT_WITH_SENTENCEPIECE AND EXISTS "${THIRD_PARTY_DIR}/sentencepiece/CMakeLists.txt")
    set(SPM_ENABLE_SHARED OFF CACHE BOOL "" FORCE)
    set(SPM_ENABLE_TCMALLOC OFF CACHE BOOL "" FORCE)
    set(SPM_BUILD_TEST OFF CACHE BOOL "" FORCE)
    # Cross-compile: use host protoc/flatc (Android-built tools cannot run on the build PC).
    if(DEFINED ENV{SPM_PROTOC_EXECUTABLE})
        set(SPM_PROTOC_EXECUTABLE "$ENV{SPM_PROTOC_EXECUTABLE}" CACHE FILEPATH "" FORCE)
    endif()
    if(DEFINED ENV{SPM_FLATC_EXECUTABLE})
        set(SPM_FLATC_EXECUTABLE "$ENV{SPM_FLATC_EXECUTABLE}" CACHE FILEPATH "" FORCE)
    endif()
    add_subdirectory(${THIRD_PARTY_DIR}/sentencepiece sentencepiece_build EXCLUDE_FROM_ALL)
    target_link_libraries(offline_translator sentencepiece-static)
    # Propagate absl headers used by sentencepiece_processor.h
    if(TARGET absl::status)
        target_link_libraries(offline_translator absl::status absl::strings)
    endif()
    target_compile_definitions(offline_translator PRIVATE OT_HAS_SENTENCEPIECE=1)
    message(STATUS "SentencePiece: ENABLED")
else()
    target_compile_definitions(offline_translator PRIVATE OT_HAS_SENTENCEPIECE=0)
    message(WARNING "SentencePiece not found under cpp/third_party/sentencepiece — JNI returns errors until vendored")
endif()

# ---- whisper.cpp ----
if(OT_WITH_WHISPER AND EXISTS "${THIRD_PARTY_DIR}/whisper.cpp/CMakeLists.txt")
    set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    add_subdirectory(${THIRD_PARTY_DIR}/whisper.cpp whisper_build EXCLUDE_FROM_ALL)
    target_link_libraries(offline_translator whisper)
    target_compile_definitions(offline_translator PRIVATE OT_HAS_WHISPER=1)
    message(STATUS "whisper.cpp: ENABLED")
else()
    target_compile_definitions(offline_translator PRIVATE OT_HAS_WHISPER=0)
    message(WARNING "whisper.cpp not found — STT JNI stub active")
endif()

# ---- Sherpa-ONNX TTS (optional; large) ----
if(OT_WITH_SHERPA_TTS AND EXISTS "${THIRD_PARTY_DIR}/sherpa-onnx/CMakeLists.txt")
    set(SHERPA_ONNX_ENABLE_TTS ON CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_PYTHON OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_TESTS OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_BINARY OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_CHECK OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_WEBSOCKET OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_GPU OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_PORTAUDIO OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_SPEAKER_DIARIZATION OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_BUILD_C_API_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_C_API ON CACHE BOOL "" FORCE)
    set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
    add_subdirectory(${THIRD_PARTY_DIR}/sherpa-onnx sherpa_build EXCLUDE_FROM_ALL)
    target_link_libraries(offline_translator sherpa-onnx-c-api)
    target_compile_definitions(offline_translator PRIVATE OT_HAS_SHERPA=1)
    message(STATUS "sherpa-onnx TTS: ENABLED")
else()
    target_compile_definitions(offline_translator PRIVATE OT_HAS_SHERPA=0)
    message(WARNING "sherpa-onnx not enabled — TTS JNI stub active (see third_party/README)")
endif()

# ---- Tesseract (optional; needs leptonica) ----
if(OT_WITH_TESSERACT AND EXISTS "${THIRD_PARTY_DIR}/tesseract/CMakeLists.txt")
    add_subdirectory(${THIRD_PARTY_DIR}/tesseract tesseract_build EXCLUDE_FROM_ALL)
    target_link_libraries(offline_translator libtesseract)
    target_compile_definitions(offline_translator PRIVATE OT_HAS_TESSERACT=1)
    message(STATUS "Tesseract: ENABLED")
else()
    target_compile_definitions(offline_translator PRIVATE OT_HAS_TESSERACT=0)
    message(WARNING "Tesseract not enabled — OCR JNI stub active")
endif()
