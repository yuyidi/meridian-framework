import { flushPromises, mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { loadDictOptions } from '@/api/system/dict';
import type { DictItemOptionResponse } from '@/api/system/types';
import DictSelect from './DictSelect.vue';

vi.mock('@/api/system/dict', () => ({
  loadDictOptions: vi.fn(),
}));

const options: DictItemOptionResponse[] = [
  { id: 'option-disabled', label: '已停用', value: 'DISABLED', sort: 2 },
  { id: 'option-active', label: '已启用', value: 'ACTIVE', sort: 1 },
];

describe('DictSelect', () => {
  beforeEach(() => {
    vi.mocked(loadDictOptions).mockReset();
  });

  it('loads options by dictionary code', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue([]);

    mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await flushPromises();

    expect(loadDictOptions).toHaveBeenCalledWith('user-status');
  });

  it('renders API options in their returned order', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue(options);

    const wrapper = mount(DictSelect, {
      props: {
        code: 'user-status',
        modelValue: null,
        placeholder: '请选择状态',
      },
    });
    await flushPromises();

    const optionElements = wrapper.findAll('option');
    expect(optionElements.map((option) => option.text())).toEqual([
      '请选择状态',
      '已停用',
      '已启用',
    ]);
    expect(optionElements.map((option) => option.attributes('value'))).toEqual([
      '',
      'DISABLED',
      'ACTIVE',
    ]);
  });

  it('emits update:modelValue when an option is selected', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue(options);

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await flushPromises();

    await wrapper.find('select').setValue('ACTIVE');

    expect(wrapper.emitted('update:modelValue')).toEqual([['ACTIVE']]);
  });

  it('emits null when the placeholder is selected', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue(options);

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: 'ACTIVE' },
    });
    await flushPromises();

    await wrapper.find('select').setValue('');

    expect(wrapper.emitted('update:modelValue')).toEqual([[null]]);
    expect(wrapper.findAll('option')[0]?.attributes('disabled')).toBeUndefined();
  });

  it('reloads when the code changes and ignores stale responses', async () => {
    const genderOptions: DictItemOptionResponse[] = [
      { id: 'option-gender-male', label: '男', value: 'MALE', sort: 1 },
    ];
    let resolveFirst: (value: DictItemOptionResponse[]) => void = () => undefined;
    let resolveSecond: (value: DictItemOptionResponse[]) => void = () => undefined;
    vi.mocked(loadDictOptions)
      .mockImplementationOnce(
        () =>
          new Promise<DictItemOptionResponse[]>((resolve) => {
            resolveFirst = resolve;
          }),
      )
      .mockImplementationOnce(
        () =>
          new Promise<DictItemOptionResponse[]>((resolve) => {
            resolveSecond = resolve;
          }),
      );

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await nextTick();
    await wrapper.setProps({ code: 'gender' });

    expect(loadDictOptions).toHaveBeenNthCalledWith(2, 'gender');
    resolveFirst(options);
    await flushPromises();
    expect(wrapper.text()).not.toContain('已停用');

    resolveSecond(genderOptions);
    await flushPromises();
    expect(wrapper.text()).toContain('男');
  });

  it('shows loading state while options are being fetched', async () => {
    let resolveOptions: (value: DictItemOptionResponse[]) => void = () => undefined;
    vi.mocked(loadDictOptions).mockImplementation(
      () =>
        new Promise<DictItemOptionResponse[]>((resolve) => {
          resolveOptions = resolve;
        }),
    );

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await nextTick();

    const select = wrapper.find('select');
    expect(select.attributes('aria-busy')).toBe('true');
    expect(select.attributes('disabled')).toBeDefined();
    expect(wrapper.text()).toContain('正在加载');

    resolveOptions(options);
    await flushPromises();

    expect(select.attributes('aria-busy')).toBeUndefined();
    expect(select.attributes('disabled')).toBeUndefined();
    expect(wrapper.text()).toContain('已启用');
  });

  it('shows inline API errors', async () => {
    vi.mocked(loadDictOptions).mockRejectedValue(new Error('字典服务不可用'));

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null },
    });
    await flushPromises();

    const error = wrapper.find('[role="alert"]');
    expect(error.text()).toBe('字典服务不可用');
    expect(wrapper.find('select').attributes('aria-busy')).toBeUndefined();
  });

  it('respects the disabled prop', async () => {
    vi.mocked(loadDictOptions).mockResolvedValue(options);

    const wrapper = mount(DictSelect, {
      props: { code: 'user-status', modelValue: null, disabled: true },
    });
    await flushPromises();

    expect(wrapper.find('select').attributes('disabled')).toBeDefined();
  });
});
