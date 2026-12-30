import 'package:flutter/gestures.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_hbb/common/widgets/gestures.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('single-finger scrolling keeps the dominant axis and partial movement', () {
    final vertical = OneFingerScroll(const Offset(100, 100));
    expect(vertical.update(const Offset(101, 93)), Offset.zero);
    expect(vertical.update(const Offset(102, 87)), const Offset(0, -1));
    expect(vertical.update(const Offset(130, 88)), Offset.zero);
    expect(vertical.update(const Offset(130, 112)), const Offset(0, 2));

    final horizontal = OneFingerScroll(const Offset(100, 100));
    expect(horizontal.update(const Offset(126, 103)), const Offset(2, 0));
    expect(horizontal.update(const Offset(112, 104)), const Offset(-1, 0));
  });

  testWidgets('double tap and hold drags from the second contact', (tester) async {
    final events = <Offset>[];
    var released = false;
    await tester.pumpWidget(RawGestureDetector(
      behavior: HitTestBehavior.opaque,
      gestures: {
        HoldTapMoveGestureRecognizer:
            GestureRecognizerFactoryWithHandlers<HoldTapMoveGestureRecognizer>(
          () => HoldTapMoveGestureRecognizer(),
          (gesture) {
            gesture.requireHold = true;
            gesture.onHoldDragStart = (d) => events.add(d.localPosition);
            gesture.onHoldDragUpdate = (d) => events.add(d.localPosition);
            gesture.onHoldDragEnd = (_) => released = true;
          },
        ),
      },
      child: const SizedBox.expand(),
    ));
    await tester.tapAt(const Offset(90, 100));
    await tester.pump(kDoubleTapMinTime);
    final finger = await tester.startGesture(const Offset(100, 100));
    await tester.pump(kDoubleTapTimeout);
    await finger.moveBy(const Offset(45, 0));
    await finger.up();
    expect(events, [const Offset(100, 100), const Offset(145, 100)]);
    expect(released, isTrue);

    events.clear();
    await tester.tapAt(const Offset(90, 100));
    await tester.pump(kDoubleTapMinTime);
    await tester.dragFrom(const Offset(90, 100), const Offset(0, 50));
    await tester.pump(kDoubleTapTimeout);
    expect(events, isEmpty);
  });

  testWidgets('mouse mode keeps small movements after a double-tap drag starts',
      (tester) async {
    final deltas = <Offset>[];
    await tester.pumpWidget(RawGestureDetector(
      behavior: HitTestBehavior.opaque,
      gestures: {
        HoldTapMoveGestureRecognizer:
            GestureRecognizerFactoryWithHandlers<HoldTapMoveGestureRecognizer>(
          () => HoldTapMoveGestureRecognizer(),
          (gesture) {
            gesture.onHoldDragUpdate = (d) => deltas.add(d.delta);
            gesture.onHoldDragEnd = (_) {};
          },
        ),
      },
      child: const SizedBox.expand(),
    ));
    const start = Offset(100, 100);
    await tester.tapAt(start);
    await tester.pump(kDoubleTapMinTime);
    final finger = await tester.startGesture(start);
    await tester.pump(kDoubleTapTimeout);
    await finger.moveBy(const Offset(6, 0));
    await finger.moveBy(const Offset(-2, 0));
    await finger.up();
    expect(deltas, [const Offset(6, 0), const Offset(-2, 0)]);
  });

  testWidgets('a held pair scrolls at the cursor until either finger lifts',
      (tester) async {
    final wheel = <Offset>[];
    final canvas = <double>[];
    await tester.pumpWidget(RawGestureDetector(
      behavior: HitTestBehavior.opaque,
      gestures: {
        CustomTouchGestureRecognizer:
            GestureRecognizerFactoryWithHandlers<CustomTouchGestureRecognizer>(
          () => CustomTouchGestureRecognizer(),
          (gesture) {
            gesture.mobileGestures = true;
            gesture.onTwoFingerScroll = wheel.add;
            gesture.onTwoFingerScaleUpdate = (d) => canvas.add(d.scale);
          },
        ),
      },
      child: const SizedBox.expand(),
    ));
    for (final delta in [const Offset(0, 48), const Offset(-48, 0)]) {
      final a = await tester.startGesture(const Offset(100, 100));
      final b = await tester.startGesture(const Offset(200, 100));
      await tester.pump(kDoubleTapTimeout);
      await a.moveBy(delta);
      await b.moveBy(delta);
      await a.up();
      await b.moveBy(delta);
      await b.up();
    }
    expect(wheel, [const Offset(0, 4), const Offset(-4, 0)]);
    expect(canvas, isEmpty);

    final a = await tester.startGesture(const Offset(100, 100));
    final b = await tester.startGesture(const Offset(200, 100));
    await tester.pump(kDoubleTapTimeout);
    await a.moveBy(const Offset(-25, 0));
    await b.moveBy(const Offset(25, 0));
    await b.up();
    await a.up();
    expect(canvas.last, greaterThan(1));
    expect(wheel.length, 2);
  });

  testWidgets('lifting either finger ends pan and zoom until all fingers lift',
      (tester) async {
    var canvas = Offset.zero;
    var scale = 1.0;
    var ends = 0;
    final otherDrags = <Offset>[];
    await tester.pumpWidget(RawGestureDetector(
      behavior: HitTestBehavior.opaque,
      gestures: {
        CustomTouchGestureRecognizer:
            GestureRecognizerFactoryWithHandlers<CustomTouchGestureRecognizer>(
          () => CustomTouchGestureRecognizer(),
          (gesture) {
            gesture.mobileGestures = true;
            gesture.onOneFingerPanUpdate = (d) => otherDrags.add(d.delta);
            gesture.onThreeFingerPanUpdate = (d) => otherDrags.add(d.delta);
            gesture.onTwoFingerScaleUpdate = (d) {
              canvas += d.focalPointDelta;
              scale = d.scale;
            };
            gesture.onTwoFingerScaleEnd = (_) => ends++;
          },
        ),
      },
      child: const SizedBox.expand(),
    ));
    final a = await tester.startGesture(const Offset(100, 100), pointer: 1);
    final b = await tester.startGesture(const Offset(200, 100), pointer: 2);
    await a.moveBy(const Offset(0, 45));
    await b.moveBy(const Offset(0, 45));
    expect(canvas.dy, greaterThan(0));
    expect(scale, closeTo(1, 0.001));
    await a.moveBy(const Offset(-30, 0));
    await b.moveBy(const Offset(30, 0));
    expect(scale, greaterThan(1));
    final afterDrag = canvas;
    final afterPinch = scale;
    await b.up();
    expect(ends, 1);
    final replacement = await tester.startGesture(const Offset(710, 410));
    await replacement.moveBy(const Offset(-90, 0));
    await replacement.up();
    await a.moveBy(const Offset(40, 0));
    await a.up();
    expect(canvas, afterDrag);
    expect(scale, afterPinch);
    expect(ends, 1);

    final first = await tester.startGesture(const Offset(100, 100));
    final second = await tester.startGesture(const Offset(200, 100));
    await first.moveBy(const Offset(0, 50));
    await second.moveBy(const Offset(0, 50));
    expect(canvas, isNot(afterDrag));
    final beforeThird = canvas;
    final third = await tester.startGesture(const Offset(300, 150));
    await third.moveBy(const Offset(70, 0));
    await third.up();
    await first.moveBy(const Offset(50, 0));
    await second.moveBy(const Offset(50, 0));
    await first.up();
    await second.up();
    expect(canvas, beforeThird);
    expect(otherDrags, isEmpty);
  });

  testWidgets(
      'desktop keeps separate two and three finger gestures',
      (tester) async {
    final recognizer = CustomTouchGestureRecognizer();
    addTearDown(recognizer.dispose);
    final updates = <String>[];
    recognizer.onTwoFingerScaleUpdate = (_) => updates.add('scale');
    recognizer.onThreeFingerPanUpdate = (_) => updates.add('wheel');
    void move(int count) => recognizer.onUpdate!(ScaleUpdateDetails(
        pointerCount: count, focalPointDelta: const Offset(6, 0)));

    move(2);
    move(3);
    move(2);
    expect(updates, ['scale', 'wheel']);
    await tester.pump(const Duration(milliseconds: 120));
    move(2);
    await tester.pump(const Duration(milliseconds: 90));
    move(2);
    expect(updates, ['scale', 'wheel', 'scale']);
  });
}
