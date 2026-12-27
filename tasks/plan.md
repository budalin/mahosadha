# Offline Myanmar dictation

1. Export the pinned Conformer encoder, preprocessing and CTC head into a local ONNX file. Compare the published example with PyTorch before relying on browser output.
2. Run inference in a dedicated browser worker. Load the runtime and model from the frontend, never upload audio, and release the microphone on stop, cancellation or navigation.
3. Share one recorder across the five editable knowledge sections. Verify the destination, preserved text and error paths using simulated microphone input with networking disabled after initialization.

The app still needs its own backend for signing in and saving. Limit each clip to 30 seconds to bound attention memory and allow repeat dictation.
