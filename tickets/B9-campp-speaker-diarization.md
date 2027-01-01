# Ticket B9: CAM++ Offline Speaker Diarization & UI Speaker Pills

- **Status**: Done
- **Blocked By**: B8
- **Blocks**: None

## Acceptance Criteria
1. Download `campplus.onnx` + `pyannote-seg.int8.onnx` into `app/src/main/assets/diarization-campp/`; update `.gitignore`.
2. Implement `SpeakerDiarizer.kt` wrapping `OfflineSpeakerDiarization` from `sherpa-onnx-2.0.4.aar`.
3. Wire into `TinyAsrEngine.kt` (with `setDiarizationEnabled`) and Settings toggle **`화자 구분 (CAM++)`**.
4. Render Apple-style colored `화자 N` pills in `NotesAndDetailUi.kt`.
